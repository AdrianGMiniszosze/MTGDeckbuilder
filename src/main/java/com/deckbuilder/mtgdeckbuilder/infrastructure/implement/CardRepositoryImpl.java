package com.deckbuilder.mtgdeckbuilder.infrastructure.implement;

import com.deckbuilder.mtgdeckbuilder.infrastructure.CardRepositoryCustom;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardLegalityEntity;
import com.deckbuilder.mtgdeckbuilder.model.CardSearchCriteria;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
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
        log.debug("Searching cards with criteria: {}", criteria);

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
        typedQuery.setFirstResult((int) pageable.getOffset());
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
            if (normalized.isEmpty()) {
                conditions.add("(c.color_identity IS NULL OR LENGTH(c.color_identity) = 0)");
            } else {
                conditions.add("LENGTH(c.color_identity) = ?");
                params.add(normalized.length());
                for (char color : normalized.toCharArray()) {
                    conditions.add("c.color_identity LIKE ?");
                    params.add("%" + color + "%");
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
                conditions.add("(c.power IS NOT NULL AND c.power >= ?)");
                params.add(criteria.getPowerMin());
            } else {
                log.debug("Invalid power min value: {}", criteria.getPowerMin());
            }
        }
        if (criteria.getPowerMax() != null) {
            if (isInteger(criteria.getPowerMax())) {
                conditions.add("(c.power IS NOT NULL AND c.power <= ?)");
                params.add(criteria.getPowerMax());
            } else {
                log.debug("Invalid power max value: {}", criteria.getPowerMax());
            }
        }
        if (criteria.getToughnessMin() != null) {
            if (isInteger(criteria.getToughnessMin())) {
                conditions.add("(c.toughness IS NOT NULL AND c.toughness >= ?)");
                params.add(criteria.getToughnessMin());
            } else {
                log.debug("Invalid toughness min value: {}", criteria.getToughnessMin());
            }
        }
        if (criteria.getToughnessMax() != null) {
            if (isInteger(criteria.getToughnessMax())) {
                conditions.add("(c.toughness IS NOT NULL AND c.toughness <= ?)");
                params.add(criteria.getToughnessMax());
            } else {
                log.debug("Invalid toughness max value: {}", criteria.getToughnessMax());
            }
        }
        if (criteria.getSetId() != null) {
            conditions.add("c.set_id = ?");
            params.add(criteria.getSetId());
        }
        if (hasText(criteria.getTextContains())) {
            conditions.add("LOWER(c.card_text) LIKE ?");
            params.add("%" + criteria.getTextContains().toLowerCase(Locale.ROOT) + "%");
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

    private static String uniqueSort(CardSearchCriteria criteria) {
        final String sortBy = criteria.getSortBy() != null
                ? criteria.getSortBy().toLowerCase(Locale.ROOT)
                : "name";
        final String column = switch (sortBy) {
            case "cmc" -> "cmc";
            case "rarity" -> "rarity";
            case "type" -> "card_type";
            case "power" -> "power";
            case "toughness" -> "toughness";
            case "set" -> "set_id";
            default -> "card_name";
        };
        final String direction = "desc".equalsIgnoreCase(criteria.getSortOrder()) ? "DESC" : "ASC";
        return "rep." + column + " " + direction;
    }

    private record UniqueFilter(String where, List<Object> params) {
    }

    @Override
    public List<CardEntity> findRandomCards(int count, String type, String rarity, Long formatId) {
        log.debug("Finding {} random cards with type={}, rarity={}, formatId={}", count, type, rarity, formatId);

        final StringBuilder sql = new StringBuilder("SELECT c.* FROM cards c ");
        if (formatId != null) {
            sql.append("JOIN card_legality cl ON c.id = cl.card_id ");
        }
        sql.append("WHERE c.is_obsolete = false ");

        if (hasText(type)) {
            sql.append("AND LOWER(c.card_type) LIKE ? ");
        }
        if (hasText(rarity)) {
            sql.append("AND LOWER(c.rarity) = ? ");
        }
        if (formatId != null) {
            sql.append("AND cl.format_id = ? ");
        }
        sql.append("ORDER BY RANDOM() LIMIT ?");

        // Every value is bound as a parameter: type and rarity come from the
        // request and must never be concatenated into the statement.
        final Query query = entityManager.createNativeQuery(sql.toString(), CardEntity.class);

        int paramIndex = 1;
        if (hasText(type)) {
            query.setParameter(paramIndex++, "%" + type.toLowerCase() + "%");
        }
        if (hasText(rarity)) {
            query.setParameter(paramIndex++, rarity.toLowerCase());
        }
        if (formatId != null) {
            query.setParameter(paramIndex++, formatId);
        }
        query.setParameter(paramIndex, count);

        @SuppressWarnings("unchecked")
        List<CardEntity> results = query.getResultList();

        log.debug("Found {} random cards", results.size());
        return results;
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

        // Name filter (maps to card_name column)
        if (criteria.getName() != null && !criteria.getName().trim().isEmpty()) {
            predicates.add(cb.like(cb.lower(cardRoot.get("name")),
                "%" + criteria.getName().toLowerCase() + "%"));
        }

        // Type filter (maps to card_type column)
        if (criteria.getType() != null && !criteria.getType().trim().isEmpty()) {
            predicates.add(cb.like(cb.lower(cardRoot.get("cardType")),
                "%" + criteria.getType().toLowerCase() + "%"));
        }

        // Rarity filter
        if (criteria.getRarity() != null && !criteria.getRarity().trim().isEmpty()) {
            predicates.add(cb.equal(cb.lower(cardRoot.get("rarity")),
                criteria.getRarity().toLowerCase()));
        }

        // Color identity filter: exact set equality, independent of order.
        // A substring match would make "W" match "WU"; requiring the same
        // length plus every requested color avoids that without trusting the
        // stored order (SQL wildcards are not used for equality).
        if (criteria.getColors() != null && !criteria.getColors().trim().isEmpty()) {
            final String normalized = criteria.getColors().trim()
                .toUpperCase(Locale.ROOT)
                .chars()
                .filter(ch -> "WUBRG".indexOf(ch) >= 0)
                .distinct()
                .collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append)
                .toString();
            if (normalized.isEmpty()) {
                predicates.add(cb.or(
                    cb.isNull(cardRoot.get("colorIdentity")),
                    cb.equal(cb.length(cardRoot.get("colorIdentity")), 0)));
            } else {
                predicates.add(cb.equal(
                    cb.length(cardRoot.get("colorIdentity")), normalized.length()));
                normalized.chars()
                    .mapToObj(ch -> String.valueOf((char) ch))
                    .forEach(color -> predicates.add(cb.like(cardRoot.get("colorIdentity"),
                        "%" + color + "%")));
            }
        }

        // CMC range filters
        if (criteria.getCmcMin() != null) {
            predicates.add(cb.greaterThanOrEqualTo(cardRoot.get("cmc"), criteria.getCmcMin()));
        }
        if (criteria.getCmcMax() != null) {
            predicates.add(cb.lessThanOrEqualTo(cardRoot.get("cmc"), criteria.getCmcMax()));
        }

        // Power range filters (with null checks)
        if (criteria.getPowerMin() != null) {
            try {
                int powerMin = Integer.parseInt(criteria.getPowerMin());
                predicates.add(cb.and(
                    cb.isNotNull(cardRoot.get("power")),
                    cb.greaterThanOrEqualTo(cardRoot.get("power"), criteria.getPowerMin())
                ));
            } catch (NumberFormatException e) {
                log.debug("Invalid power min value: {}", criteria.getPowerMin());
            }
        }
        if (criteria.getPowerMax() != null) {
            try {
                int powerMax = Integer.parseInt(criteria.getPowerMax());
                predicates.add(cb.and(
                    cb.isNotNull(cardRoot.get("power")),
                    cb.lessThanOrEqualTo(cardRoot.get("power"), criteria.getPowerMax())
                ));
            } catch (NumberFormatException e) {
                log.debug("Invalid power max value: {}", criteria.getPowerMax());
            }
        }

        // Toughness range filters (with null checks)
        if (criteria.getToughnessMin() != null) {
            try {
                int toughnessMin = Integer.parseInt(criteria.getToughnessMin());
                predicates.add(cb.and(
                    cb.isNotNull(cardRoot.get("toughness")),
                    cb.greaterThanOrEqualTo(cardRoot.get("toughness"), criteria.getToughnessMin())
                ));
            } catch (NumberFormatException e) {
                log.debug("Invalid toughness min value: {}", criteria.getToughnessMin());
            }
        }
        if (criteria.getToughnessMax() != null) {
            try {
                int toughnessMax = Integer.parseInt(criteria.getToughnessMax());
                predicates.add(cb.and(
                    cb.isNotNull(cardRoot.get("toughness")),
                    cb.lessThanOrEqualTo(cardRoot.get("toughness"), criteria.getToughnessMax())
                ));
            } catch (NumberFormatException e) {
                log.debug("Invalid toughness max value: {}", criteria.getToughnessMax());
            }
        }

        // Set ID filter (maps to card_set column)
        if (criteria.getSetId() != null) {
            predicates.add(cb.equal(cardRoot.get("cardSetId"), criteria.getSetId()));
        }

        // Text contains filter (maps to card_text column)
        if (criteria.getTextContains() != null && !criteria.getTextContains().trim().isEmpty()) {
            predicates.add(cb.like(cb.lower(cardRoot.get("cardText")),
                "%" + criteria.getTextContains().toLowerCase() + "%"));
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
        String sortBy = criteria.getSortBy() != null ? criteria.getSortBy() : "name";
        String sortOrder = criteria.getSortOrder() != null ? criteria.getSortOrder() : "asc";

        Order order;
        switch (sortBy.toLowerCase()) {
            case "cmc":
                order = "desc".equals(sortOrder) ? cb.desc(cardRoot.get("cmc")) : cb.asc(cardRoot.get("cmc"));
                break;
            case "rarity":
                order = "desc".equals(sortOrder) ? cb.desc(cardRoot.get("rarity")) : cb.asc(cardRoot.get("rarity"));
                break;
            case "type":
                order = "desc".equals(sortOrder) ? cb.desc(cardRoot.get("cardType")) : cb.asc(cardRoot.get("cardType"));
                break;
            case "power":
                order = "desc".equals(sortOrder) ? cb.desc(cardRoot.get("power")) : cb.asc(cardRoot.get("power"));
                break;
            case "toughness":
                order = "desc".equals(sortOrder) ? cb.desc(cardRoot.get("toughness")) : cb.asc(cardRoot.get("toughness"));
                break;
            case "set":
                order = "desc".equals(sortOrder) ? cb.desc(cardRoot.get("cardSetId")) : cb.asc(cardRoot.get("cardSetId"));
                break;
            case "name":
            default:
                order = "desc".equals(sortOrder) ? cb.desc(cardRoot.get("name")) : cb.asc(cardRoot.get("name"));
                break;
        }

        query.orderBy(order);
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
