package com.deckbuilder.mtgdeckbuilder.infrastructure.exception;

/**
 * The collection payload or filter cannot be accepted.
 */
public class InvalidCollectionDataException extends DomainException {

	public InvalidCollectionDataException(String message) {
		super(message);
	}
}
