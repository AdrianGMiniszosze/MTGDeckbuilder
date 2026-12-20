package com.deckbuilder.mtgdeckbuilder.infrastructure.exception;

public class CanonicalCardTagKeyConflictException extends DomainException {
	public CanonicalCardTagKeyConflictException(String key) {
		super("Canonical card tag key already exists: " + key);
	}
}
