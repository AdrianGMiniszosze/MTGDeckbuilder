package com.deckbuilder.mtgdeckbuilder.application.tagging;

public class TaggingOutputValidationException extends RuntimeException {
	public TaggingOutputValidationException() {
		super("Invalid model output");
	}
}
