package com.deckbuilder.mtgdeckbuilder.model;

public record CanonicalCardTagProposalData(
		String proposedKey,
		String labelEs,
		String labelEn,
		String definition,
		String family,
		String visibility) {
}
