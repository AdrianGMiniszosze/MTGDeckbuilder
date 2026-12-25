package com.deckbuilder.mtgdeckbuilder.model.tagging;

import java.time.OffsetDateTime;
import java.util.UUID;

public record TaggingRunItemView(
		UUID id,
		UUID oracleId,
		Long fallbackCardId,
		String contentFingerprint,
		String outcome,
		String errorCode,
		OffsetDateTime createdAt) {
}
