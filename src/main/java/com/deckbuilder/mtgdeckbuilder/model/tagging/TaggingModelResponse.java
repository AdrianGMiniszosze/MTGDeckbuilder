package com.deckbuilder.mtgdeckbuilder.model.tagging;

import java.math.BigDecimal;

public record TaggingModelResponse(
		String content,
		Long inputTokens,
		Long outputTokens,
		BigDecimal estimatedCost) {
	public TaggingModelResponse(String content) {
		this(content, null, null, null);
	}

	public TaggingModelResponse {
		if ((inputTokens != null && inputTokens < 0)
				|| (outputTokens != null && outputTokens < 0)
				|| (estimatedCost != null && estimatedCost.signum() < 0)) {
			throw new IllegalArgumentException("Negative tagging model usage");
		}
	}
}
