package com.deckbuilder.mtgdeckbuilder.model;

import java.time.OffsetDateTime;
import java.util.UUID;

public record CanonicalCardTagProposal(
		UUID id,
		String proposedKey,
		String labelEs,
		String labelEn,
		String definition,
		String family,
		String visibility,
		String status,
		String createdBy,
		String reviewedBy,
		UUID mergedIntoTagId,
		String reviewNote,
		OffsetDateTime createdAt,
		OffsetDateTime reviewedAt) {
}
