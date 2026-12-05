package com.deckbuilder.mtgdeckbuilder.model;

import lombok.Builder;
import lombok.Data;

import java.util.List;

/**
 * A page of collection entries plus the two totals the contract exposes:
 * matching rows and the sum of their quantities.
 */
@Data
@Builder
public class CollectionListResult {
	private List<CollectionEntry> entries;
	private int totalEntries;
	private int totalCards;

	public static CollectionListResult of(List<CollectionEntry> entries, int totalEntries, int totalCards) {
		return CollectionListResult.builder()
			.entries(entries)
			.totalEntries(totalEntries)
			.totalCards(totalCards)
			.build();
	}
}
