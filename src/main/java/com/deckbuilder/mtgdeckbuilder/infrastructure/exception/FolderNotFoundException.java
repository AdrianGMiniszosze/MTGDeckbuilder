package com.deckbuilder.mtgdeckbuilder.infrastructure.exception;

/**
 * Folder does not exist or belongs to another user. Folders are private, so a
 * foreign folder is hidden exactly like a foreign private deck.
 */
public class FolderNotFoundException extends DomainException {

	public FolderNotFoundException(Long id) {
		super("Folder not found with id: " + id);
	}
}
