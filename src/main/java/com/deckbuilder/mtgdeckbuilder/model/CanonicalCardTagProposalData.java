package com.deckbuilder.mtgdeckbuilder.model;

public record CanonicalCardTagProposalData(
		String proposedKey,
		String label,
		String definition,
		String family,
		String visibility) {
}
