package com.deckbuilder.mtgdeckbuilder.model.tagging;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TaggingModelRequestTest {
	@Test
	void requiresExactlyOneCardIdentity() {
		assertThatThrownBy(() -> new TaggingModelRequest("0.2", null, null, List.of(), List.of(), "normal", List.of()))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new TaggingModelRequest("0.2", UUID.randomUUID(), 42L,
				List.of(), List.of(), "normal", List.of()))
				.isInstanceOf(IllegalArgumentException.class);
	}
}
