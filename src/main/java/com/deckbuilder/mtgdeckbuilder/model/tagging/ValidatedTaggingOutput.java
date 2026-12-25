package com.deckbuilder.mtgdeckbuilder.model.tagging;

import java.util.List;
import java.util.UUID;

public record ValidatedTaggingOutput(
		UUID oracleId,
		Long cardId,
		List<TaggingAssignment> assignments,
		boolean abstain,
		String reviewNote,
		List<TaggingVocabularyGap> vocabularyGaps) {
	public ValidatedTaggingOutput {
		assignments = List.copyOf(assignments);
		vocabularyGaps = List.copyOf(vocabularyGaps);
	}

	public record TaggingAssignment(UUID tagId, String intensity, String confidence, String evidence) {
	}

	public record TaggingVocabularyGap(String suggestedKey, String explanation) {
	}
}
