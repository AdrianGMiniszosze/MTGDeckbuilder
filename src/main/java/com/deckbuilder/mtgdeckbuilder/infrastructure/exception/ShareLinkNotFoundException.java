package com.deckbuilder.mtgdeckbuilder.infrastructure.exception;

/**
 * Generic share-link failure. Missing, expired, revoked and malformed tokens
 * intentionally share this response so callers cannot probe deck existence.
 */
public class ShareLinkNotFoundException extends DomainException {

	public ShareLinkNotFoundException() {
		super("Share link not found");
	}
}
