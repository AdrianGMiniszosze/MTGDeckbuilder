package com.deckbuilder.mtgdeckbuilder.infrastructure.exception;

/**
 * Import text is malformed or exceeds the configured limits. The text itself is
 * never included in the message or logs.
 */
public class InvalidImportTextException extends DomainException {

	public InvalidImportTextException(String message) {
		super(message);
	}
}
