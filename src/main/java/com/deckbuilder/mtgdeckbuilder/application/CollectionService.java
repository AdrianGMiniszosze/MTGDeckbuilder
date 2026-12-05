package com.deckbuilder.mtgdeckbuilder.application;

import com.deckbuilder.mtgdeckbuilder.model.CollectionEntry;
import com.deckbuilder.mtgdeckbuilder.model.CollectionEntryResult;
import com.deckbuilder.mtgdeckbuilder.model.CollectionListResult;
import com.deckbuilder.mtgdeckbuilder.model.CollectionSearchCriteria;

public interface CollectionService {

	/**
	 * Lists only the caller's entries. The owner comes from the token, never
	 * from a request parameter.
	 */
	CollectionListResult getCollection(CollectionSearchCriteria criteria, int pageSize, int pageNumber);

	/**
	 * Adds cards, merging into the row with the same printing, finish, condition
	 * and language. Returns the resulting row and whether it was created.
	 */
	CollectionEntryResult addEntry(Long userId, CollectionEntry entry);

	CollectionEntry updateQuantity(Long userId, Long entryId, Integer quantity);

	void deleteEntry(Long userId, Long entryId);
}
