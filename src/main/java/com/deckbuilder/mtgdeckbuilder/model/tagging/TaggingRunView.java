package com.deckbuilder.mtgdeckbuilder.model.tagging;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record TaggingRunView(
		UUID id,
		String mode,
		String status,
		String errorCode,
		String provider,
		String model,
		String playbookVersion,
		Long vocabularyVersion,
		String vocabularyFingerprint,
		int processed,
		int skipped,
		int proposed,
		int abstained,
		int failed,
		Long inputTokens,
		Long outputTokens,
		BigDecimal estimatedCost,
		Long durationMillis,
		OffsetDateTime startedAt,
		OffsetDateTime completedAt) {
}
