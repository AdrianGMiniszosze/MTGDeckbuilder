package com.deckbuilder.mtgdeckbuilder.infrastructure.exception;

/**
 * A list would create more rows than the deck editor accepts.
 */
public class DeckTooLargeException extends DomainException {

	public DeckTooLargeException(String message) {
		super(message);
	}
}
