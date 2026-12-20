package com.deckbuilder.mtgdeckbuilder.infrastructure.exception;

public class TaggerMappingNotFoundException extends DomainException {
	public TaggerMappingNotFoundException() {
		super("Tagger mapping not found");
	}
}
