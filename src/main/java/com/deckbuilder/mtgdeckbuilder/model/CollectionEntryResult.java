package com.deckbuilder.mtgdeckbuilder.model;

/**
 * Result of adding cards to a collection. {@code created} drives the 201/200
 * distinction: a new row is 201, a merged row is 200.
 */
public record CollectionEntryResult(CollectionEntry entry, boolean created) {
}
