package com.deckbuilder.mtgdeckbuilder.infrastructure.exception;

/**
 * Adding the requested quantity would push a collection row above the cap.
 */
public class CollectionQuantityLimitException extends DomainException {

	public CollectionQuantityLimitException(int limit) {
		super("Collection quantity cannot exceed " + limit + " copies per entry");
	}
}
