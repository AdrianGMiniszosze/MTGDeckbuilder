package com.deckbuilder.mtgdeckbuilder.infrastructure.exception;

/**
 * The collection entry does not exist or belongs to another user. The two
 * cases are deliberately indistinguishable so ids cannot be probed.
 */
public class CollectionEntryNotFoundException extends DomainException {

	public CollectionEntryNotFoundException(Long id) {
		super("Collection entry not found with id: " + id);
	}
}
