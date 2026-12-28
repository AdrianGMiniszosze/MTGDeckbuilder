package com.deckbuilder.mtgdeckbuilder.application.tagging;

public class TaggingBudgetExceededException extends RuntimeException {
	public TaggingBudgetExceededException(String code) {
		super(code);
	}
}
