package com.deckbuilder.mtgdeckbuilder.infrastructure.exception;

public class TaggerVersionNotFoundException extends DomainException {
	public TaggerVersionNotFoundException() {
		super("Tagger import version not found or incomplete");
	}
}
