package com.deckbuilder.mtgdeckbuilder.infrastructure.implement;

import com.deckbuilder.mtgdeckbuilder.infrastructure.CardPrintingCandidate;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CardRepositoryCustom;
import com.deckbuilder.mtgdeckbuilder.infrastructure.SqlLikePattern;
import com.deckbuilder.mtgdeckbuilder.infrastructure.TextSearchTerms;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardLegalityEntity;
import com.deckbuilder.mtgdeckbuilder.model.CardColor;
import com.deckbuilder.mtgdeckbuilder.model.CardSearchCriteria;
import com.deckbuilder.mtgdeckbuilder.model.ColorMatchMode;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.*;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.query.NullPrecedence;
import org.hibernate.query.SortDirection;
import org.hibernate.query.criteria.HibernateCriteriaBuilder;
import org.hibernate.query.criteria.JpaExpression;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * Custom implementation of CardRepository using EntityManager for dynamic queries
 */
@Repository
@Slf4j
public class CardRepositoryImpl implements CardRepositoryCustom {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public Page<CardEntity> searchCardsWithDetailedCriteria(CardSearchCriteria criteria, Pageable pageable) {
        log.debug("Searching cards with detailed criteria");

        CriteriaBuilder cb = entityManager.getCriteriaBuilder();

        // Query for actual results
        CriteriaQuery<CardEntity> query = cb.createQuery(CardEntity.class);
        Root<CardEntity> cardRoot = query.from(CardEntity.class);

        // Build predicates dynamically
        List<Predicate> predicates = buildPredicates(cb, query, cardRoot, criteria);

        if (!predicates.isEmpty()) {
            query.where(cb.and(predicates.toArray(new Predicate[0])));
        }

        // Apply sorting
        applySorting(cb, query, cardRoot, criteria);

        // Create typed query with pagination
        TypedQuery<CardEntity> typedQuery = entityManager.createQuery(query);
        typedQuery.setFirstResult(Math.toIntExact(pageable.getOffset()));
        typedQuery.setMaxResults(pageable.getPageSize());

        List<CardEntity> results = typedQuery.getResultList();

        // Get total count
        long total = getTotalCount(criteria);

        log.debug("Found {} cards out of {} total", results.size(), total);

        return new PageImpl<>(results, pageable, total);
    }

    @Override
    public Page<CardEntity> searchUniqueCardsWithDetailedCriteria(CardSearchCriteria criteria, Pageable pageable) {
        final UniqueFilter filter = buildUniqueFilter(criteria);
        final String distinctSql = """
                SELECT DISTINCT ON (c.oracle_id, CASE WHEN c.oracle_id IS NULL THEN c.id END) c.*
                FROM cards c
                LEFT JOIN sets s ON s.id = c.set_id
                WHERE %s
                ORDER BY c.oracle_id, CASE WHEN c.oracle_id IS NULL THEN c.id END,
                         s.released_at DESC NULLS LAST, c.id DESC
                """.formatted(filter.where());
        final String pageSql = """
                SELECT rep.*
                FROM (%s) rep
                ORDER BY %s, rep.id ASC
                LIMIT ? OFFSET ?
                """.formatted(distinctSql, uniqueSort(criteria));

        final Query pageQuery = this.entityManager.createNativeQuery(pageSql, CardEntity.class);
        bind(pageQuery, filter.params());
        final int next = filter.params().size() + 1;
        pageQuery.setParameter(next, pageable.getPageSize());
        pageQuery.setParameter(next + 1, pageable.getOffset());

        @SuppressWarnings("unchecked")
        final List<CardEntity> results = pageQuery.getResultList();
        return new PageImpl<>(results, pageable, countUnique(filter));
    }

    private long countUnique(UniqueFilter filter) {
        final String countSql = """
                SELECT COUNT(*)
                FROM (
                    SELECT DISTINCT ON (c.oracle_id, CASE WHEN c.oracle_id IS NULL THEN c.id END) c.id
                    FROM cards c
                    LEFT JOIN sets s ON s.id = c.set_id
                    WHERE %s
                    ORDER BY c.oracle_id, CASE WHEN c.oracle_id IS NULL THEN c.id END,
                             s.released_at DESC NULLS LAST, c.id DESC
                ) counted
                """.formatted(filter.where());
        final Query countQuery = this.entityManager.createNativeQuery(countSql);
        bind(countQuery, filter.params());
        return ((Number) countQuery.getSingleResult()).longValue();
    }

    private static void bind(Query query, List<Object> params) {
        for (int index = 0; index < params.size(); index++) {
            query.setParameter(index + 1, params.get(index));
        }
    }

    private UniqueFilter buildUniqueFilter(CardSearchCriteria criteria) {
        final List<String> conditions = new ArrayList<>();
        final List<Object> params = new ArrayList<>();

        if (!Boolean.TRUE.equals(criteria.getIncludeObsolete())) {
            conditions.add("c.is_obsolete = false");
        }
        if (Boolean.TRUE.equals(criteria.getCommanderOnly())) {
            conditions.add("""
                    ((LOWER(c.type_line) LIKE '%legendary%' AND LOWER(c.type_line) LIKE '%creature%')
                     OR LOWER(c.card_text) LIKE '%can be your commander%'
                     OR (LOWER(c.type_line) LIKE '%enchantment%' AND LOWER(c.type_line) LIKE '%background%'))
                    """.strip());
        }
        if (hasText(criteria.getName())) {
            conditions.add("LOWER(c.card_name) LIKE ?");
            params.add("%" + criteria.getName().toLowerCase(Locale.ROOT) + "%");
        }
        if (hasText(criteria.getType())) {
            conditions.add("LOWER(c.card_type) LIKE ?");
            params.add("%" + criteria.getType().toLowerCase(Locale.ROOT) + "%");
        }
        if (hasText(criteria.getRarity())) {
            conditions.add("LOWER(c.rarity) = ?");
            params.add(criteria.getRarity().toLowerCase(Locale.ROOT));
        }
        if (hasText(criteria.getColors())) {
            final String normalized = normalizeColors(criteria.getColors());
            if (criteria.getColorsMatch() == ColorMatchMode.WITHIN) {
                for (char color : "WUBRG".toCharArray()) {
                    if (normalized.indexOf(color) < 0) {
                        conditions.add("""
                                NOT (
                                    EXISTS (
                                        SELECT 1 FROM card_color_identity cci
                                        WHERE cci.card_id = c.id AND cci.color = ?
                                    )
                                    OR (
                                        NOT EXISTS (
                                            SELECT 1 FROM card_color_identity cci
                                            WHERE cci.card_id = c.id
                                        )
                                        AND strpos(COALESCE(c.color_identity, ''), ?) > 0
                                    )
                                )
                                """.strip());
                        params.add(String.valueOf(color));
                        params.add(String.valueOf(color));
                    }
                }
            } else {
                conditions.add("""
                        (
                            (EXISTS (
                                SELECT 1 FROM card_color_identity cci
                                WHERE cci.card_id = c.id
                             )
                             AND (SELECT COUNT(*) FROM card_color_identity cci
                                  WHERE cci.card_id = c.id) = ?)
                            OR
                            (NOT EXISTS (
                                SELECT 1 FROM card_color_identity cci
                                WHERE cci.card_id = c.id
                             )
                             AND length(COALESCE(c.color_identity, '')) = ?)
                        )
                        """.strip());
                params.add(normalized.length());
                params.add(normalized.length());
                for (char color : normalized.toCharArray()) {
                    conditions.add("""
                            (
                                EXISTS (
                                    SELECT 1 FROM card_color_identity cci
                                    WHERE cci.card_id = c.id AND cci.color = ?
                                )
                                OR (
                                    NOT EXISTS (
                                        SELECT 1 FROM card_color_identity cci
                                        WHERE cci.card_id = c.id
                                    )
                                    AND strpos(COALESCE(c.color_identity, ''), ?) > 0
                                )
                            )
                            """.strip());
                    params.add(String.valueOf(color));
                    params.add(String.valueOf(color));
                }
            }
        }
        if (criteria.getCmcMin() != null) {
            conditions.add("c.cmc >= ?");
            params.add(criteria.getCmcMin());
        }
        if (criteria.getCmcMax() != null) {
            conditions.add("c.cmc <= ?");
            params.add(criteria.getCmcMax());
        }
        if (criteria.getPowerMin() != null) {
            if (isInteger(criteria.getPowerMin())) {
                conditions.add(statSql("c.power") + " >= ?");
                params.add(Integer.valueOf(criteria.getPowerMin()));
            } else {
                log.debug("Invalid power minimum filter");
            }
        }
        if (criteria.getPowerMax() != null) {
            if (isInteger(criteria.getPowerMax())) {
                conditions.add(statSql("c.power") + " <= ?");
                params.add(Integer.valueOf(criteria.getPowerMax()));
            } else {
                log.debug("Invalid power maximum filter");
            }
        }
        if (criteria.getToughnessMin() != null) {
            if (isInteger(criteria.getToughnessMin())) {
                conditions.add(statSql("c.toughness") + " >= ?");
                params.add(Integer.valueOf(criteria.getToughnessMin()));
            } else {
                log.debug("Invalid toughness minimum filter");
            }
        }
        if (criteria.getToughnessMax() != null) {
            if (isInteger(criteria.getToughnessMax())) {
                conditions.add(statSql("c.toughness") + " <= ?");
                params.add(Integer.valueOf(criteria.getToughnessMax()));
            } else {
                log.debug("Invalid toughness maximum filter");
            }
        }
        if (criteria.getSetId() != null) {
            conditions.add("c.set_id = ?");
            params.add(criteria.getSetId());
        }
        final List<String> textTerms = criteria.getTextTerms() != null
                ? criteria.getTextTerms()
                : TextSearchTerms.parse(criteria.getTextContains());
        for (final String term : textTerms) {
            conditions.add("LOWER(c.card_text) LIKE ? ESCAPE '\\'");
            params.add(SqlLikePattern.contains(term));
        }
        if (hasText(criteria.getKeywords())) {
            for (final String keyword : normalizeKeywords(criteria.getKeywords())) {
                conditions.add("""
                        EXISTS (
                            SELECT 1 FROM card_keywords k
                            WHERE k.card_id = c.id AND LOWER(k.keyword) = ?
                        )
                        """.strip());
                params.add(keyword);
            }
        }
        if (criteria.getIsFoil() != null) {
            conditions.add("c.foil = ?");
            params.add(criteria.getIsFoil());
        }
        if (criteria.getIsPromo() != null) {
            conditions.add("c.promo = ?");
            params.add(criteria.getIsPromo());
        }
        if (hasText(criteria.getLanguage())) {
            conditions.add("c.language = ?");
            params.add(criteria.getLanguage());
        }
        if (criteria.getFormatId() != null) {
            conditions.add("""
                    EXISTS (
                        SELECT 1 FROM card_legality cl
                        WHERE cl.card_id = c.id
                          AND cl.format_id = ?
                          AND LOWER(cl.legality_status) IN ('legal', 'restricted')
                    )
                    """.strip());
            params.add(criteria.getFormatId());
        }

        return new UniqueFilter(conditions.isEmpty() ? "1=1" : String.join(" AND ", conditions),
                List.copyOf(params));
    }

    private static String normalizeColors(String colors) {
        return colors.trim()
            .toUpperCase(Locale.ROOT)
            .chars()
            .filter(ch -> "WUBRG".indexOf(ch) >= 0)
            .distinct()
            .collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append)
            .toString();
    }

    private static boolean isInteger(String value) {
        try {
            Integer.parseInt(value);
            return true;
        } catch (NumberFormatException exception) {
            return false;
        }
    }

    /**
     * Lower-cased, de-duplicated keywords. The filter requires all of them.
     */
    private static List<String> normalizeKeywords(String raw) {
        return Arrays.stream(raw.split(","))
            .map(keyword -> keyword.trim().toLowerCase(Locale.ROOT))
            .filter(keyword -> !keyword.isEmpty())
            .distinct()
            .toList();
    }

    private static String uniqueSort(CardSearchCriteria criteria) {
        final String sortBy = criteria.getSortBy() != null
                ? criteria.getSortBy().toLowerCase(Locale.ROOT)
                : "name";
        final String expression = switch (sortBy) {
            case "cmc" -> "rep.cmc";
            case "rarity" -> """
                    CASE LOWER(rep.rarity)
                        WHEN 'common' THEN 0
                        WHEN 'uncommon' THEN 1
                        WHEN 'rare' THEN 2
                        WHEN 'mythic' THEN 3
                        WHEN 'special' THEN 4
                        WHEN 'bonus' THEN 5
                        ELSE 6
                    END""";
            case "type" -> "rep.card_type";
            case "power" -> statSql("rep.power");
            case "toughness" -> statSql("rep.toughness");
            case "set" -> "rep.set_id";
            default -> "rep.card_name";
        };
        final String direction = "desc".equalsIgnoreCase(criteria.getSortOrder()) ? "DESC" : "ASC";
        return expression + " " + direction + " NULLS LAST";
    }

    /** Numeric stats sort and filter by digits only; values such as {@code *} or {@code 1+*} become null. */
    private static String statSql(String column) {
        return "CASE WHEN regexp_replace(" + column + ", '[0-9]', '', 'g') = '' AND " + column
                + " <> '' THEN CAST(" + column + " AS INTEGER) END";
    }

    private record UniqueFilter(String where, List<Object> params) {
    }

    @Override
    public List<CardEntity> findRandomCards(int count, String type, String rarity, Long formatId) {
        log.debug("Finding {} random cards", count);
        if (count <= 0) {
            return List.of();
        }

        final StringBuilder join = new StringBuilder();
        final StringBuilder where = new StringBuilder(" WHERE c.is_obsolete = false");
        final List<Object> params = new ArrayList<>();
        if (formatId != null) {
            join.append(" JOIN card_legality cl ON cl.card_id = c.id AND cl.format_id = ?")
                .append(" AND LOWER(cl.legality_status) IN ('legal', 'restricted')");
            params.add(formatId);
        }
        if (hasText(type)) {
            where.append(" AND LOWER(c.card_type) LIKE ?");
            params.add("%" + type.toLowerCase(Locale.ROOT) + "%");
        }
        if (hasText(rarity)) {
            where.append(" AND LOWER(c.rarity) = ?");
            params.add(rarity.toLowerCase(Locale.ROOT));
        }

        final long[] bounds = this.randomBounds(join.toString(), where.toString(), params);
        if (bounds == null) {
            return List.of();
        }
        final long start = bounds[0] + (long) (Math.random() * (bounds[1] - bounds[0] + 1));

        final List<CardEntity> results = new ArrayList<>(
                this.randomSlice(join.toString(), where.toString(), params, start, null, count));
        if (results.size() < count && start > bounds[0]) {
            results.addAll(this.randomSlice(join.toString(), where.toString(), params, bounds[0], start,
                    count - results.size()));
        }

        log.debug("Found {} random cards", results.size());
        return results;
    }

    @Override
    public List<CardPrintingCandidate> findPrintingsByNames(Collection<String> normalizedNames) {
        if (normalizedNames.isEmpty()) {
            return List.of();
        }
        final Query query = this.entityManager.createNativeQuery("""
                SELECT c.id, c.card_name, c.collector_number, s.code, s.released_at
                FROM cards c
                LEFT JOIN sets s ON s.id = c.set_id
                WHERE LOWER(c.card_name) IN (:names)
                   OR LOWER(split_part(c.card_name, ' // ', 1)) IN (:names)
                """);
        query.setParameter("names", normalizedNames);
        @SuppressWarnings("unchecked")
        final List<Object[]> rows = query.getResultList();
        return rows.stream().map(CardRepositoryImpl::toCandidate).toList();
    }

    @Override
    public List<CardPrintingCandidate> findPrintingsBySetCodes(Collection<String> normalizedSetCodes,
            Collection<String> normalizedCollectorNumbers) {
        if (normalizedSetCodes.isEmpty() || normalizedCollectorNumbers.isEmpty()) {
            return List.of();
        }
        final Query query = this.entityManager.createNativeQuery("""
                SELECT c.id, c.card_name, c.collector_number, s.code, s.released_at
                FROM cards c
                JOIN sets s ON s.id = c.set_id
                WHERE LOWER(s.code) IN (:setCodes)
                  AND LOWER(c.collector_number) IN (:collectorNumbers)
                """);
        query.setParameter("setCodes", normalizedSetCodes);
        query.setParameter("collectorNumbers", normalizedCollectorNumbers);
        @SuppressWarnings("unchecked")
        final List<Object[]> rows = query.getResultList();
        return rows.stream().map(CardRepositoryImpl::toCandidate).toList();
    }

    private static CardPrintingCandidate toCandidate(Object[] row) {
        return new CardPrintingCandidate(((Number) row[0]).longValue(), (String) row[1], (String) row[2],
                (String) row[3], toLocalDate(row[4]));
    }

    static LocalDate toLocalDate(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof LocalDate localDate) {
            return localDate;
        }
        if (value instanceof java.sql.Date sqlDate) {
            return sqlDate.toLocalDate();
        }
        if (value instanceof java.util.Date date) {
            return new java.sql.Date(date.getTime()).toLocalDate();
        }
        return null;
    }

    /** Min and max id of the matching rows, or null when there are none. */
    private long[] randomBounds(String join, String where, List<Object> params) {
        final Query query = this.entityManager.createNativeQuery(
                "SELECT MIN(c.id), MAX(c.id) FROM cards c" + join + where);
        bind(query, params);
        final Object[] row = (Object[]) query.getSingleResult();
        if (row == null || row[0] == null || row[1] == null) {
            return null;
        }
        return new long[] { ((Number) row[0]).longValue(), ((Number) row[1]).longValue() };
    }

    /**
     * Reads a contiguous id slice. Wrapping with an exclusive upper bound keeps
     * the two slices disjoint and avoids duplicates.
     */
    private List<CardEntity> randomSlice(String join, String where, List<Object> params, long from,
            Long toExclusive, int limit) {
        final String sql = "SELECT c.* FROM cards c" + join + where + " AND c.id >= ?"
                + (toExclusive != null ? " AND c.id < ?" : "") + " ORDER BY c.id LIMIT ?";
        final Query query = this.entityManager.createNativeQuery(sql, CardEntity.class);
        bind(query, params);
        int index = params.size() + 1;
        query.setParameter(index++, from);
        if (toExclusive != null) {
            query.setParameter(index++, toExclusive);
        }
        query.setParameter(index, limit);
        @SuppressWarnings("unchecked")
        final List<CardEntity> rows = query.getResultList();
        return rows;
    }

    private static boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }

    private List<Predicate> buildPredicates(CriteriaBuilder cb, CriteriaQuery<?> query, Root<CardEntity> cardRoot,
            CardSearchCriteria criteria) {
        List<Predicate> predicates = new ArrayList<>();

        // Obsolete cards are hidden unless the caller explicitly asks for them.
        if (!Boolean.TRUE.equals(criteria.getIncludeObsolete())) {
            predicates.add(cb.isFalse(cardRoot.get("isObsolete")));
        }

        // Commander-eligible cards: legendary creatures, cards that say they
        // can be the commander, and Backgrounds for the second slot.
        if (Boolean.TRUE.equals(criteria.getCommanderOnly())) {
            final Expression<String> typeLine = cb.lower(cardRoot.get("typeLine"));
            final Expression<String> cardText = cb.lower(cardRoot.get("cardText"));
            predicates.add(cb.or(
                cb.and(cb.like(typeLine, "%legendary%"), cb.like(typeLine, "%creature%")),
                cb.like(cardText, "%can be your commander%"),
                cb.and(cb.like(typeLine, "%enchantment%"), cb.like(typeLine, "%background%"))
            ));
        }

        // Name filter (maps to card_name column)
        if (criteria.getName() != null && !criteria.getName().trim().isEmpty()) {
            predicates.add(cb.like(cb.lower(cardRoot.get("name")),
                "%" + criteria.getName().toLowerCase(Locale.ROOT) + "%"));
        }

        // Type filter (maps to card_type column)
        if (criteria.getType() != null && !criteria.getType().trim().isEmpty()) {
            predicates.add(cb.like(cb.lower(cardRoot.get("cardType")),
                "%" + criteria.getType().toLowerCase(Locale.ROOT) + "%"));
        }

        // Rarity filter
        if (criteria.getRarity() != null && !criteria.getRarity().trim().isEmpty()) {
            predicates.add(cb.equal(cb.lower(cardRoot.get("rarity")),
                criteria.getRarity().toLowerCase(Locale.ROOT)));
        }

        // The child rows are authoritative when present; manual seeds may only
        // populate cards.color_identity, so fall back to its compact WUBRG value.
        if (criteria.getColors() != null && !criteria.getColors().trim().isEmpty()) {
            final String normalized = criteria.getColors().trim()
                .toUpperCase(Locale.ROOT)
                .chars()
                .filter(ch -> "WUBRG".indexOf(ch) >= 0)
                .distinct()
                .collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append)
                .toString();
            final Expression<Collection<CardColor>> identityColors =
                    cardRoot.<Collection<CardColor>>get("colorIdentityColors");
            final Expression<String> compactIdentity = cb.coalesce(cardRoot.<String>get("colorIdentity"),
                    cb.literal(""));
            final Predicate noIdentityRows = cb.equal(cb.size(identityColors), 0);
            if (criteria.getColorsMatch() == ColorMatchMode.WITHIN) {
                for (final CardColor color : CardColor.values()) {
                    if (normalized.indexOf(color.name()) < 0) {
                        final Predicate inRows = cb.isMember(color, identityColors);
                        final Predicate inCompact = cb.and(noIdentityRows,
                                cb.greaterThan(cb.locate(compactIdentity, color.name()), 0));
                        predicates.add(cb.not(cb.or(inRows, inCompact)));
                    }
                }
            } else {
                final Predicate rowsExact = cb.and(cb.greaterThan(cb.size(identityColors), 0),
                        cb.equal(cb.size(identityColors), normalized.length()));
                final Predicate compactExact = cb.and(noIdentityRows,
                        cb.equal(cb.length(compactIdentity), normalized.length()));
                predicates.add(cb.or(rowsExact, compactExact));
                normalized.chars()
                    .mapToObj(ch -> String.valueOf((char) ch))
                    .map(CardColor::valueOf)
                    .forEach(color -> predicates.add(cb.or(cb.isMember(color, identityColors),
                            cb.and(noIdentityRows,
                                    cb.greaterThan(cb.locate(compactIdentity, color.name()), 0)))));
            }
        }

        // CMC range filters
        if (criteria.getCmcMin() != null) {
            predicates.add(cb.greaterThanOrEqualTo(cardRoot.get("cmc"), criteria.getCmcMin()));
        }
        if (criteria.getCmcMax() != null) {
            predicates.add(cb.lessThanOrEqualTo(cardRoot.get("cmc"), criteria.getCmcMax()));
        }

        // Power range filters; non-numeric stats become null and do not match.
        if (criteria.getPowerMin() != null) {
            try {
                final int powerMin = Integer.parseInt(criteria.getPowerMin());
                predicates.add(cb.ge(numericStat(cb, cardRoot.get("power")), powerMin));
            } catch (NumberFormatException e) {
                log.debug("Invalid power minimum filter");
            }
        }
        if (criteria.getPowerMax() != null) {
            try {
                final int powerMax = Integer.parseInt(criteria.getPowerMax());
                predicates.add(cb.le(numericStat(cb, cardRoot.get("power")), powerMax));
            } catch (NumberFormatException e) {
                log.debug("Invalid power maximum filter");
            }
        }

        // Toughness range filters; non-numeric stats become null and do not match.
        if (criteria.getToughnessMin() != null) {
            try {
                final int toughnessMin = Integer.parseInt(criteria.getToughnessMin());
                predicates.add(cb.ge(numericStat(cb, cardRoot.get("toughness")), toughnessMin));
            } catch (NumberFormatException e) {
                log.debug("Invalid toughness minimum filter");
            }
        }
        if (criteria.getToughnessMax() != null) {
            try {
                final int toughnessMax = Integer.parseInt(criteria.getToughnessMax());
                predicates.add(cb.le(numericStat(cb, cardRoot.get("toughness")), toughnessMax));
            } catch (NumberFormatException e) {
                log.debug("Invalid toughness maximum filter");
            }
        }

        // Set ID filter (maps to card_set column)
        if (criteria.getSetId() != null) {
            predicates.add(cb.equal(cardRoot.get("cardSetId"), criteria.getSetId()));
        }

        // Text terms are an AND filter; each term is a case-insensitive substring.
        final List<String> textTerms = criteria.getTextTerms() != null
                ? criteria.getTextTerms()
                : TextSearchTerms.parse(criteria.getTextContains());
        for (final String term : textTerms) {
            predicates.add(cb.like(cb.lower(cardRoot.get("cardText")),
                SqlLikePattern.contains(term), '\\'));
        }

        // Keywords are an AND filter: every requested keyword must be present.
        if (criteria.getKeywords() != null && !criteria.getKeywords().trim().isEmpty()) {
            for (final String keyword : normalizeKeywords(criteria.getKeywords())) {
                final Join<CardEntity, String> keywordJoin = cardRoot.join("keywords");
                predicates.add(cb.equal(cb.lower(keywordJoin), keyword));
            }
        }

        // Foil filter
        if (criteria.getIsFoil() != null) {
            predicates.add(cb.equal(cardRoot.get("foil"), criteria.getIsFoil()));
        }

        // Promo filter
        if (criteria.getIsPromo() != null) {
            predicates.add(cb.equal(cardRoot.get("promo"), criteria.getIsPromo()));
        }

        // Language filter
        if (criteria.getLanguage() != null && !criteria.getLanguage().trim().isEmpty()) {
            predicates.add(cb.equal(cardRoot.get("language"), criteria.getLanguage()));
        }

        // Format filter: the card must be legal (or restricted) in that format.
        if (criteria.getFormatId() != null) {
            final Subquery<Long> legality = query.subquery(Long.class);
            final Root<CardLegalityEntity> legalityRoot = legality.from(CardLegalityEntity.class);
            legality.select(legalityRoot.get("cardId"))
                .where(cb.equal(legalityRoot.get("cardId"), cardRoot.get("id")),
                    cb.equal(legalityRoot.get("formatId"), criteria.getFormatId()),
                    cb.lower(legalityRoot.get("legalityStatus")).in("legal", "restricted"));
            predicates.add(cb.exists(legality));
        }

        return predicates;
    }

    private void applySorting(CriteriaBuilder cb, CriteriaQuery<CardEntity> query, Root<CardEntity> cardRoot, CardSearchCriteria criteria) {
        final String sortBy = criteria.getSortBy() != null
                ? criteria.getSortBy().toLowerCase(Locale.ROOT)
                : "name";
        final boolean descending = "desc".equalsIgnoreCase(criteria.getSortOrder());

        final Order order = switch (sortBy) {
            case "cmc" -> descending ? cb.desc(cardRoot.get("cmc")) : cb.asc(cardRoot.get("cmc"));
            case "rarity" -> rarityOrder(cb, cardRoot, descending);
            case "type" -> descending ? cb.desc(cardRoot.get("cardType")) : cb.asc(cardRoot.get("cardType"));
            case "power" -> statOrder(cb, cardRoot.get("power"), descending);
            case "toughness" -> statOrder(cb, cardRoot.get("toughness"), descending);
            case "set" -> descending ? cb.desc(cardRoot.get("cardSetId")) : cb.asc(cardRoot.get("cardSetId"));
            default -> descending ? cb.desc(cardRoot.get("name")) : cb.asc(cardRoot.get("name"));
        };

        query.orderBy(order);
    }

    /** Game order: common, uncommon, rare, mythic, special, bonus. */
    private static Order rarityOrder(CriteriaBuilder cb, Root<CardEntity> cardRoot, boolean descending) {
        final Expression<String> rarity = cb.lower(cardRoot.get("rarity"));
        final Expression<Integer> rank = cb.<Integer>selectCase()
                .when(cb.equal(rarity, "common"), 0)
                .when(cb.equal(rarity, "uncommon"), 1)
                .when(cb.equal(rarity, "rare"), 2)
                .when(cb.equal(rarity, "mythic"), 3)
                .when(cb.equal(rarity, "special"), 4)
                .when(cb.equal(rarity, "bonus"), 5)
                .otherwise(6);
        return descending ? cb.desc(rank) : cb.asc(rank);
    }

    /** Numeric stats sort by their digits; anything else is null and lands last. */
    private static Order statOrder(CriteriaBuilder cb, Expression<String> stat, boolean descending) {
        final HibernateCriteriaBuilder hibernate = (HibernateCriteriaBuilder) cb;
        final JpaExpression<Integer> value = numericStat(cb, stat);
        return hibernate.sort(value, descending ? SortDirection.DESCENDING : SortDirection.ASCENDING,
                NullPrecedence.LAST);
    }

    /**
     * Numeric stats contain digits only; non-numeric values become null for both
     * range filters and sorting.
     */
    private static JpaExpression<Integer> numericStat(CriteriaBuilder cb, Expression<String> stat) {
        final HibernateCriteriaBuilder hibernate = (HibernateCriteriaBuilder) cb;
        final JpaExpression<String> nonDigits = hibernate.function("regexp_replace", String.class, stat,
                cb.literal("[0-9]"), cb.literal(""), cb.literal("g"));
        final Predicate numeric = cb.and(cb.equal(nonDigits, ""), cb.notEqual(stat, ""));
        final JpaExpression<String> numericText = hibernate.function("nullif", String.class,
                cb.<String>selectCase().when(numeric, stat).otherwise(cb.nullLiteral(String.class)),
                cb.literal(""));
        return hibernate.cast(numericText, Integer.class);
    }

    private long getTotalCount(CardSearchCriteria criteria) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Long> countQuery = cb.createQuery(Long.class);
        Root<CardEntity> cardRoot = countQuery.from(CardEntity.class);

        countQuery.select(cb.countDistinct(cardRoot.get("id")));

        List<Predicate> predicates = buildPredicates(cb, countQuery, cardRoot, criteria);

        if (!predicates.isEmpty()) {
            countQuery.where(cb.and(predicates.toArray(new Predicate[0])));
        }

        return entityManager.createQuery(countQuery).getSingleResult();
    }
}
