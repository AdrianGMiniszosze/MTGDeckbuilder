package com.deckbuilder.mtgdeckbuilder.model.tagging;

import java.util.UUID;

public record TaggingVocabularyEntry(
		UUID id,
		String key,
		String family,
		String label,
		String definition,
		boolean active) {
}
