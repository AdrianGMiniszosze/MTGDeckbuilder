package com.deckbuilder.mtgdeckbuilder.model;

public enum DeckReviewDecision {
	APPROVE("approve"),
	REJECT("reject");

	private final String value;

	DeckReviewDecision(String value) {
		this.value = value;
	}

	public String getValue() {
		return this.value;
	}

	public static DeckReviewDecision fromValue(String value) {
		return "reject".equalsIgnoreCase(value) ? REJECT : APPROVE;
	}
}
