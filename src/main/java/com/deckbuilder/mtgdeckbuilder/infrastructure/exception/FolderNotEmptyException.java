package com.deckbuilder.mtgdeckbuilder.infrastructure.exception;

/**
 * Folder still contains decks or child folders. Deleting it would lose data, so
 * the caller must empty it first.
 */
public class FolderNotEmptyException extends DomainException {

	public FolderNotEmptyException(Long id) {
		super("Folder " + id + " is not empty; move or delete its contents first");
	}
}
