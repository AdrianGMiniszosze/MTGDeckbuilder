package com.deckbuilder.mtgdeckbuilder.infrastructure.exception;

import java.util.UUID;

public class TaggingRecommendationNotFoundException extends DomainException {
	public TaggingRecommendationNotFoundException(UUID id) {
		super("Tag recommendation not found: " + id);
	}
}
