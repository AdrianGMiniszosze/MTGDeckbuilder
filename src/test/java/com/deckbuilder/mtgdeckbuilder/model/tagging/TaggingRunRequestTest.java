package com.deckbuilder.mtgdeckbuilder.model.tagging;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TaggingRunRequestTest {
	@Test
	void rejectsMissingOrUnsupportedModeAndOutOfRangePilotLimits() {
		assertThatThrownBy(() -> new TaggingRunRequest(null, true, 1, null))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new TaggingRunRequest("unknown", true, 1, null))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new TaggingRunRequest("pilot", true, null, null))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new TaggingRunRequest("full", true, 0, null))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new TaggingRunRequest("incremental", true, 1_001, null))
				.isInstanceOf(IllegalArgumentException.class);
	}
}
