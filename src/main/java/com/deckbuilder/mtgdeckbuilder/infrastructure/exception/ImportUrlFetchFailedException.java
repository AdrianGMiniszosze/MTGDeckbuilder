package com.deckbuilder.mtgdeckbuilder.infrastructure.exception;

public class ImportUrlFetchFailedException extends DomainException {

	public ImportUrlFetchFailedException(String message) {
		super(message);
	}
}
