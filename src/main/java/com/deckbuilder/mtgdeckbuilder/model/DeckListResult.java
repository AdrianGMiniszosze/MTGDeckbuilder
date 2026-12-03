package com.deckbuilder.mtgdeckbuilder.model;

import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
public class DeckListResult {
	private List<Deck> decks;
	private int totalCount;

	public static DeckListResult of(List<Deck> decks, int totalCount) {
		return DeckListResult.builder().decks(decks).totalCount(totalCount).build();
	}
}
