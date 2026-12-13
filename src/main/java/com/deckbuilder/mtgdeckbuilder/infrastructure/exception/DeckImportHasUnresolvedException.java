package com.deckbuilder.mtgdeckbuilder.infrastructure.exception;

/**
 * A replace import found card lines that do not resolve, so nothing was written.
 */
public class DeckImportHasUnresolvedException extends DomainException {

	public DeckImportHasUnresolvedException(int unresolvedLines) {
		super("Replace import has " + unresolvedLines + " unresolved card line(s); nothing was changed");
	}
}
