package com.deckbuilder.mtgdeckbuilder.infrastructure.exception;

public class InvalidCanonicalCardTagException extends DomainException {
	public InvalidCanonicalCardTagException(String message) {
		super(message);
	}
}
