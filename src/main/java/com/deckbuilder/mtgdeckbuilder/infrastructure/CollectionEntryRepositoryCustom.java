package com.deckbuilder.mtgdeckbuilder.infrastructure;

import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CollectionEntryEntity;
import com.deckbuilder.mtgdeckbuilder.model.CollectionSearchCriteria;

import java.util.List;

/**
 * Queries that need joins to cards/sets or PostgreSQL's atomic upsert.
 */
public interface CollectionEntryRepositoryCustom {

	/**
	 * A collection page plus the two totals shown by the contract.
	 */
	record CollectionQueryResult(List<CollectionEntryEntity> entries, int totalEntries, int totalCards) {
	}

	/**
	 * Outcome of an upsert: the row id and whether it was inserted.
	 */
	record CollectionUpsertResult(Long id, boolean created) {
	}

	CollectionQueryResult search(CollectionSearchCriteria criteria, int offset, int limit);

	/**
	 * Inserts the row or merges the quantity when the identity already exists.
	 * The unique constraint makes this atomic across concurrent requests; the
	 * update is skipped when the merged quantity would exceed the limit.
	 */
	CollectionUpsertResult upsert(Long userId, Long cardId, String finish, String condition, String language,
			int quantity, int quantityLimit);
}
