package com.deckbuilder.mtgdeckbuilder.infrastructure.exception;

import java.util.UUID;

public class CanonicalCardTagProposalNotFoundException extends DomainException {
	public CanonicalCardTagProposalNotFoundException(UUID id) {
		super("Canonical card tag proposal not found: " + id);
	}
}
