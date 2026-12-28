package com.deckbuilder.mtgdeckbuilder.infrastructure.exception;

public class TaggerMappingConflictException extends DomainException {
	public TaggerMappingConflictException() {
		super("A concurrent Tagger mapping already exists");
	}
}
