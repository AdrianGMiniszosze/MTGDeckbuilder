package com.deckbuilder.mtgdeckbuilder.infrastructure.exception;

import java.util.UUID;

public class CanonicalCardTagNotFoundException extends DomainException {
	public CanonicalCardTagNotFoundException(UUID id) {
		super("Canonical card tag not found: " + id);
	}
}
