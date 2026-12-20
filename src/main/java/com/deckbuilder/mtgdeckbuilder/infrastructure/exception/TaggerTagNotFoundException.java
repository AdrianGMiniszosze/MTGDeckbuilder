package com.deckbuilder.mtgdeckbuilder.infrastructure.exception;

import java.util.UUID;

public class TaggerTagNotFoundException extends DomainException {
	public TaggerTagNotFoundException(UUID id) {
		super("Tagger tag or completed import version not found: " + id);
	}
}
