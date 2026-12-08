package com.deckbuilder.mtgdeckbuilder.model;

import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
public class DeckSummaryListResult {
	private List<DeckSummary> decks;
	private int totalCount;

	public static DeckSummaryListResult of(List<DeckSummary> decks, int totalCount) {
		return DeckSummaryListResult.builder().decks(decks).totalCount(totalCount).build();
	}
}
