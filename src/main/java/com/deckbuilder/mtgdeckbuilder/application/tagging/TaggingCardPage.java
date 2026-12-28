package com.deckbuilder.mtgdeckbuilder.application.tagging;

import java.util.List;

public record TaggingCardPage(List<TaggingCardInput> cards, TaggingCardCursor nextCursor, boolean hasMore) {
	public TaggingCardPage {
		cards = List.copyOf(cards);
		if (hasMore && (nextCursor == null || cards.isEmpty())) {
			throw new IllegalArgumentException("A non-empty page with next cursor is required when hasMore is true");
		}
	}
}
