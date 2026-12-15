package com.deckbuilder.mtgdeckbuilder.infrastructure.exception;

/**
 * A replace import found blocking issues, so nothing was written. The code stays
 * {@code IMPORT_HAS_UNRESOLVED} for contract compatibility.
 */
public class DeckImportHasUnresolvedException extends DomainException {

	public DeckImportHasUnresolvedException(int blockingIssues) {
		super("Replace import has " + blockingIssues + " blocking issue(s); nothing was changed");
	}
}
