package com.deckbuilder.mtgdeckbuilder.model;

import java.time.OffsetDateTime;
import java.util.UUID;

public record TaggerMapping(
		UUID mappingId,
		UUID taggerTagId,
		UUID canonicalTagId,
		String canonicalTagKey,
		String canonicalLabelEn,
		String createdBy,
		OffsetDateTime createdAt,
		String revokedBy,
		OffsetDateTime revokedAt) {
}
