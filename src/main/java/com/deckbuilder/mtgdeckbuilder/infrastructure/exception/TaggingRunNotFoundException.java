package com.deckbuilder.mtgdeckbuilder.infrastructure.exception;

import java.util.UUID;

public class TaggingRunNotFoundException extends DomainException {
	public TaggingRunNotFoundException(UUID id) {
		super("Tagging run not found: " + id);
	}
}
