package com.deckbuilder.mtgdeckbuilder.model;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record CanonicalCardTag(
		UUID id,
		String tagKey,
		String labelEs,
		String labelEn,
		String definition,
		String family,
		String visibility,
		String status,
		UUID mergedIntoId,
		List<String> aliases,
		long version,
		String createdBy,
		String updatedBy,
		OffsetDateTime createdAt,
		OffsetDateTime updatedAt) {
}
