package com.deckbuilder.mtgdeckbuilder.application.tagging;

import java.util.UUID;

public record TaggingRunContext(
		UUID runId,
		String mode,
		String provider,
		String model,
		String playbookVersion,
		long vocabularyVersion,
		String vocabularyFingerprint) {
}
