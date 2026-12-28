package com.deckbuilder.mtgdeckbuilder.application.tagging;

public class TaggingProviderTimeoutException extends TaggingProviderException {
	public TaggingProviderTimeoutException(String code) {
		super(code, true);
	}
}
