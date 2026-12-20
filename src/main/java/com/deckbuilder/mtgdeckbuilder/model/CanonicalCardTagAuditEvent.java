package com.deckbuilder.mtgdeckbuilder.model;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

public record CanonicalCardTagAuditEvent(
		UUID id,
		String actor,
		String action,
		String targetType,
		UUID targetId,
		Map<String, Object> details,
		OffsetDateTime createdAt) {
}
