package com.deckbuilder.mtgdeckbuilder.application.tagging;

import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingVocabularyEntry;

import java.util.List;

public record TaggingVocabularySnapshot(
		Long version,
		String fingerprint,
		List<TaggingVocabularyEntry> entries) {
	public TaggingVocabularySnapshot {
		entries = List.copyOf(entries);
	}
}
