package com.deckbuilder.mtgdeckbuilder.application.tagging;

public record TaggingPriorResult(
		String outcome,
		String contentFingerprint,
		String provider,
		String model,
		String playbookVersion,
		String vocabularyFingerprint) {
}
