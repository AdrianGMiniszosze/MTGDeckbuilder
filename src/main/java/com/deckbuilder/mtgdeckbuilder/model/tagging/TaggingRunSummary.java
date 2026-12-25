package com.deckbuilder.mtgdeckbuilder.model.tagging;

import java.math.BigDecimal;
import java.util.UUID;

public record TaggingRunSummary(
		UUID runId,
		int processed,
		int skipped,
		int proposed,
		int abstained,
		int failed,
		long elapsedMillis,
		Long inputTokens,
		Long outputTokens,
		BigDecimal estimatedCost) {
}
