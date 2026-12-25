package com.deckbuilder.mtgdeckbuilder.infrastructure.exception;

public class TaggingReviewConflictException extends DomainException {
	public TaggingReviewConflictException(String message) {
		super(message);
	}
}
