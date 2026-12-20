package com.deckbuilder.mtgdeckbuilder.infrastructure.exception;

public class CanonicalCardTagAssignmentNotFoundException extends DomainException {
	public CanonicalCardTagAssignmentNotFoundException(Long cardId, String tagId) {
		super("Canonical card tag assignment not found for card " + cardId + " and tag " + tagId);
	}
}
