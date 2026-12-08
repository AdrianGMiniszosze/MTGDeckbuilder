package com.deckbuilder.mtgdeckbuilder.infrastructure.exception;

/**
 * Another folder of the same user and parent already uses this name.
 */
public class FolderNameConflictException extends DomainException {

	public FolderNameConflictException(String name) {
		super("A folder with name '" + name + "' already exists at this level");
	}
}
