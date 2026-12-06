package com.deckbuilder.mtgdeckbuilder.infrastructure.exception;

/**
 * The caller is authenticated but did not prove knowledge of the current
 * password before changing a credential.
 */
public class InvalidCurrentPasswordException extends DomainException {

	public InvalidCurrentPasswordException() {
		super("Current password is incorrect");
	}
}
