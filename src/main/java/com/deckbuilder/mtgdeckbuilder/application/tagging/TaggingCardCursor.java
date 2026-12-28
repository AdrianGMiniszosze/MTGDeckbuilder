package com.deckbuilder.mtgdeckbuilder.application.tagging;

import java.util.UUID;

public record TaggingCardCursor(UUID oracleId, long cardId) {
	public TaggingCardCursor {
		if (cardId <= 0) {
			throw new IllegalArgumentException("Tagging card cursor requires a positive card id");
		}
	}
}
