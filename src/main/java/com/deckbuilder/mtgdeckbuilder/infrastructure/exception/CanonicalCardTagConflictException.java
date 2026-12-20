package com.deckbuilder.mtgdeckbuilder.infrastructure.exception;

public class CanonicalCardTagConflictException extends DomainException {
	public CanonicalCardTagConflictException(String message) {
		super(message);
	}
}
