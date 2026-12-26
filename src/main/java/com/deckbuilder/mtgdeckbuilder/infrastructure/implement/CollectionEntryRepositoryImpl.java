package com.deckbuilder.mtgdeckbuilder.infrastructure.implement;

import com.deckbuilder.mtgdeckbuilder.infrastructure.CollectionEntryRepositoryCustom;
import com.deckbuilder.mtgdeckbuilder.infrastructure.SqlLikePattern;
import com.deckbuilder.mtgdeckbuilder.infrastructure.config.PaginationConfig;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CollectionEntryEntity;
import com.deckbuilder.mtgdeckbuilder.model.CollectionSearchCriteria;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Native queries for the collection. The joins and the rarity ordering are
 * expressed in SQL because the entity keeps no object relations; every user
 * value is bound as a parameter and the ORDER BY column comes from a closed
 * switch, never from the request.
 */
@Repository
@Slf4j
public class CollectionEntryRepositoryImpl implements CollectionEntryRepositoryCustom {

	private static final String FROM_AND_JOINS = """
			FROM collection_entries ce
			JOIN cards c ON c.id = ce.card_id
			LEFT JOIN sets s ON s.id = c.set_id
			WHERE ce.user_id = :userId
			""";

	@PersistenceContext
	private EntityManager entityManager;

	@Override
	public CollectionQueryResult search(CollectionSearchCriteria criteria, int offset, int limit) {
		final StringBuilder where = new StringBuilder(FROM_AND_JOINS);
		final List<QueryParameter> parameters = new ArrayList<>();
		appendFilters(where, parameters, criteria);

		final String selectSql = "SELECT ce.* " + where + " ORDER BY " + orderBy(criteria.getSort(),
				criteria.getDirection()) + " LIMIT :limit OFFSET :offset";
		final Query select = this.entityManager.createNativeQuery(selectSql, CollectionEntryEntity.class);
		bind(select, parameters);
		select.setParameter("userId", criteria.getUserId());
		select.setParameter("limit", limit);
		select.setParameter("offset", offset);

		@SuppressWarnings("unchecked")
		final List<CollectionEntryEntity> entries = select.getResultList();

		final Query count = this.entityManager
			.createNativeQuery("SELECT COUNT(*), COALESCE(SUM(ce.quantity), 0) " + where);
		bind(count, parameters);
		count.setParameter("userId", criteria.getUserId());
		final Object[] totals = (Object[]) count.getSingleResult();

		final int totalEntries = PaginationConfig.toCount(((Number) totals[0]).longValue());
		final int totalCards = PaginationConfig.toCount(((Number) totals[1]).longValue());
		log.debug("Collection search returned {} of {} entries", entries.size(), totalEntries);
		return new CollectionQueryResult(entries, totalEntries, totalCards);
	}

	@Override
	public CollectionUpsertResult upsert(Long userId, Long cardId, String finish, String condition, String language,
			int quantity, int quantityLimit) {
		this.entityManager.flush();

		// xmax is 0 for a fresh insert and non-zero for the DO UPDATE branch.
		// The WHERE clause skips the update when the merged quantity would break
		// the limit, in which case no row is returned.
		final Query upsert = this.entityManager.createNativeQuery("""
				INSERT INTO collection_entries
				    (user_id, card_id, finish, condition, language, quantity, created_at, updated_at)
				VALUES (:userId, :cardId, :finish, :condition, :language, :quantity, now(), now())
				ON CONFLICT (user_id, card_id, finish, condition, language)
				DO UPDATE SET quantity = collection_entries.quantity + EXCLUDED.quantity,
				              updated_at = now()
				WHERE collection_entries.quantity + EXCLUDED.quantity <= :quantityLimit
				RETURNING id, (xmax = 0) AS created
				""");
		upsert.setParameter("userId", userId);
		upsert.setParameter("cardId", cardId);
		upsert.setParameter("finish", finish);
		upsert.setParameter("condition", condition);
		upsert.setParameter("language", language);
		upsert.setParameter("quantity", quantity);
		upsert.setParameter("quantityLimit", quantityLimit);

		@SuppressWarnings("unchecked")
		final List<Object[]> rows = upsert.getResultList();
		this.entityManager.clear();
		if (rows.isEmpty()) {
			return new CollectionUpsertResult(null, false);
		}

		final Object[] row = rows.getFirst();
		return new CollectionUpsertResult(((Number) row[0]).longValue(), Boolean.TRUE.equals(row[1]));
	}

	private static void appendFilters(StringBuilder where, List<QueryParameter> parameters,
			CollectionSearchCriteria criteria) {
		if (hasText(criteria.getSearch())) {
			where.append(" AND LOWER(c.card_name) LIKE :search ESCAPE '\\'");
			parameters.add(new QueryParameter("search", SqlLikePattern.contains(criteria.getSearch())));
		}
		if (hasText(criteria.getSet())) {
			where.append(" AND LOWER(s.code) = :setCode");
			parameters.add(new QueryParameter("setCode", criteria.getSet().trim().toLowerCase(Locale.ROOT)));
		}
		if (hasText(criteria.getRarity())) {
			where.append(" AND LOWER(c.rarity) = :rarity");
			parameters.add(new QueryParameter("rarity", criteria.getRarity().trim().toLowerCase(Locale.ROOT)));
		}
		if (hasText(criteria.getFinish())) {
			where.append(" AND ce.finish = :finish");
			parameters.add(new QueryParameter("finish", criteria.getFinish().trim().toLowerCase(Locale.ROOT)));
		}
		if (hasText(criteria.getCondition())) {
			where.append(" AND ce.condition = :condition");
			parameters.add(new QueryParameter("condition", criteria.getCondition().trim().toLowerCase(Locale.ROOT)));
		}
		if (hasText(criteria.getLanguage())) {
			where.append(" AND ce.language = :language");
			parameters.add(new QueryParameter("language", criteria.getLanguage().trim().toLowerCase(Locale.ROOT)));
		}
	}

	private static String orderBy(String sort, String direction) {
		final String column = switch (sort.toLowerCase(Locale.ROOT)) {
			case "set" -> "COALESCE(LOWER(s.code), '')";
			case "rarity" -> """
					CASE LOWER(c.rarity)
					    WHEN 'common' THEN 0
					    WHEN 'uncommon' THEN 1
					    WHEN 'rare' THEN 2
					    WHEN 'mythic' THEN 3
					    WHEN 'special' THEN 4
					    WHEN 'bonus' THEN 5
					    ELSE 6
					END""";
			case "quantity" -> "ce.quantity";
			case "updated_at" -> "ce.updated_at";
			default -> "LOWER(c.card_name)";
		};
		final String order = "desc".equalsIgnoreCase(direction) ? "DESC" : "ASC";
		// The id tie-breaker keeps pages stable when the primary key repeats.
		return column + " " + order + ", ce.id ASC";
	}

	private static void bind(Query query, List<QueryParameter> parameters) {
		for (final QueryParameter parameter : parameters) {
			query.setParameter(parameter.name(), parameter.value());
		}
	}

	private static boolean hasText(String value) {
		return value != null && !value.isBlank();
	}

	private record QueryParameter(String name, Object value) {
	}
}
