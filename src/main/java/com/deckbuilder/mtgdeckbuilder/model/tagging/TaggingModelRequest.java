package com.deckbuilder.mtgdeckbuilder.model.tagging;

import java.util.List;
import java.util.UUID;

public record TaggingModelRequest(
		String playbookVersion,
		String playbook,
		UUID oracleId,
		Long cardId,
		List<TaggingModelFace> faces,
		List<String> keywords,
		String layout,
		List<TaggingVocabularyEntry> vocabulary) {
	public TaggingModelRequest(String playbookVersion, UUID oracleId, Long cardId, List<TaggingModelFace> faces,
			List<String> keywords, String layout, List<TaggingVocabularyEntry> vocabulary) {
		this(playbookVersion, TaggingPlaybook.TEXT, oracleId, cardId, faces, keywords, layout, vocabulary);
	}

	public TaggingModelRequest {
		if ((oracleId == null) == (cardId == null)) {
			throw new IllegalArgumentException("Exactly one card identity is required");
		}
		faces = List.copyOf(faces);
		keywords = List.copyOf(keywords);
		vocabulary = List.copyOf(vocabulary);
	}
}
