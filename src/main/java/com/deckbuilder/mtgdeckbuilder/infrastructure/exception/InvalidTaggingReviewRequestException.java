package com.deckbuilder.mtgdeckbuilder.infrastructure.exception;

public class InvalidTaggingReviewRequestException extends DomainException {
	public InvalidTaggingReviewRequestException(String message) {
		super(message);
	}
}
