package com.deckbuilder.mtgdeckbuilder.model;

import java.time.OffsetDateTime;
import java.util.UUID;

public record CanonicalCardTagAssignment(
		UUID assignmentId,
		UUID tagId,
		String tagKey,
		String intensity,
		String confidence,
		String source,
		String evidence,
		long vocabularyVersion,
		String modelVersion,
		String playbookVersion,
		boolean locked,
		String createdBy,
		String updatedBy,
		OffsetDateTime createdAt,
		OffsetDateTime updatedAt) {
}
