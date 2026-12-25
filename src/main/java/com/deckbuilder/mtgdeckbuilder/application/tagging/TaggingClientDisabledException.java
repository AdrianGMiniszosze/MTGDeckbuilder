package com.deckbuilder.mtgdeckbuilder.application.tagging;

public class TaggingClientDisabledException extends RuntimeException {
	public TaggingClientDisabledException() {
		super("TAGGING_CLIENT_DISABLED");
	}
}
