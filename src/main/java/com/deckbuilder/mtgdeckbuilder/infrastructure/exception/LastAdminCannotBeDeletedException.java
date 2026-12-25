package com.deckbuilder.mtgdeckbuilder.infrastructure.exception;

public class LastAdminCannotBeDeletedException extends DomainException {

	public LastAdminCannotBeDeletedException() {
		super("Cannot delete the last administrator");
	}
}
