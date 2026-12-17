package com.deckbuilder.mtgdeckbuilder.infrastructure.exception;

/**
 * The caller tried to write a deck using a version older than the stored one.
 */
public class StaleDeckVersionException extends DomainException {

	public StaleDeckVersionException(Long deckId, Long expectedVersion, Long currentVersion) {
		super(String.format("Deck %d version conflict: expected %s, current %s", deckId, expectedVersion,
				currentVersion));
	}
}
