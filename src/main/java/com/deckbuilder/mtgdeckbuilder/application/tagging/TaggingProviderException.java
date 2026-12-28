package com.deckbuilder.mtgdeckbuilder.application.tagging;

public class TaggingProviderException extends RuntimeException {
	private final boolean retryable;

	public TaggingProviderException(String code, boolean retryable) {
		super(code);
		this.retryable = retryable;
	}

	public boolean retryable() {
		return retryable;
	}
}
