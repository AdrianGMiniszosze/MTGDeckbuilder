package com.deckbuilder.mtgdeckbuilder.model.tagging;

import java.time.OffsetDateTime;
import java.util.UUID;

public record TaggingVocabularyGapView(
		UUID id,
		UUID runId,
		UUID oracleId,
		Long fallbackCardId,
		String suggestedKey,
		String explanation,
		OffsetDateTime createdAt) {
}
