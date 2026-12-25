package com.deckbuilder.mtgdeckbuilder.model.tagging;

import java.time.OffsetDateTime;
import java.util.UUID;

public record TagRecommendationView(
		UUID id,
		UUID runId,
		UUID oracleId,
		Long fallbackCardId,
		UUID tagId,
		String intensity,
		String confidence,
		String evidence,
		String status,
		OffsetDateTime createdAt,
		String reviewedBy,
		OffsetDateTime reviewedAt,
		String reviewNote,
		boolean assignmentConflict) {
}
