package com.deckbuilder.mtgdeckbuilder.model;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Deck Validation Result Tests")
class DeckValidationResultTest {

	@Test
	@DisplayName("Should treat missing issues as empty diagnostics")
	void shouldTreatNullIssuesAsEmpty() {
		final DeckValidationResult result = DeckValidationResult.builder().issues(null).build();

		assertThat(result.getErrors()).isEmpty();
		assertThat(result.getWarnings()).isEmpty();
		assertThat(result.hasErrors()).isFalse();
	}
}
