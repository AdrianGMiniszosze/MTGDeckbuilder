package com.deckbuilder.mtgdeckbuilder.infrastructure.exception;

/**
 * Exception thrown when a query parameter is outside the range the contract
 * allows.
 */
public class InvalidQueryParameterException extends DomainException {

	public InvalidQueryParameterException(String message) {
		super(message);
	}
}
