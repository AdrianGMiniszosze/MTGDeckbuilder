package com.deckbuilder.mtgdeckbuilder.application.tagging;

public class TaggingRunInProgressException extends RuntimeException {
	public TaggingRunInProgressException() {
		super("TAGGING_RUN_IN_PROGRESS");
	}
}
