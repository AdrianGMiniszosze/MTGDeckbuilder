package com.deckbuilder.mtgdeckbuilder.model;

/**
 * How the {@code colors} filter is applied.
 */
public enum ColorMatchMode {
	/** Same color identity, ignoring order (current behaviour, default). */
	EXACT,
	/** The card identity must be a subset of the requested colors. */
	WITHIN
}
