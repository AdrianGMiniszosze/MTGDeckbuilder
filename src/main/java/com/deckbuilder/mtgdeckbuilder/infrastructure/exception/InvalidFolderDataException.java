package com.deckbuilder.mtgdeckbuilder.infrastructure.exception;

/**
 * Folder payload or hierarchy is invalid (blank name, too long, depth exceeded,
 * parent not a root folder).
 */
public class InvalidFolderDataException extends DomainException {

	public InvalidFolderDataException(String message) {
		super(message);
	}
}
