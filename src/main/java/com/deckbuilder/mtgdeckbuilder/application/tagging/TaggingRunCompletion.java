package com.deckbuilder.mtgdeckbuilder.application.tagging;

import java.math.BigDecimal;

public record TaggingRunCompletion(
		String status,
		String errorCode,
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
