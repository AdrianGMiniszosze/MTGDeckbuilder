package com.deckbuilder.mtgdeckbuilder.model.tagging;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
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
		final var runId = java.util.UUID.randomUUID();
		assertThatThrownBy(() -> new TaggingRunRequest("full", true, null, runId, runId))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("retryFailedRunId")
				.hasMessageContaining("resumeRunId");
		assertThat(new TaggingRunRequest("full", true, null, runId, null).retryFailedRunId()).isEqualTo(runId);
		assertThat(new TaggingRunRequest("full", true, null, null, runId).resumeRunId()).isEqualTo(runId);
		assertThat(new TaggingRunRequest("full", true, null, null).resumeRunId()).isNull();
	}

	@Test
	void validatesModelResponseUsageAndCardPagingRecords() {
		assertThat(new TaggingModelResponse("plain").inputTokens()).isNull();
		assertThat(new TaggingModelResponse("ok", 1L, 2L, BigDecimal.ZERO).outputTokens()).isEqualTo(2L);
		assertThatThrownBy(() -> new TaggingModelResponse("ok", -1L, null, null))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new TaggingModelResponse("ok", null, -1L, null))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new TaggingModelResponse("ok", null, null, BigDecimal.ONE.negate()))
				.isInstanceOf(IllegalArgumentException.class);
		assertThat(new com.deckbuilder.mtgdeckbuilder.application.tagging.TaggingCardCursor(null, 1L).oracleId())
				.isNull();
		assertThatThrownBy(() -> new com.deckbuilder.mtgdeckbuilder.application.tagging.TaggingCardCursor(null, 0L))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new com.deckbuilder.mtgdeckbuilder.application.tagging.TaggingCardPage(
				java.util.List.of(), null, true)).isInstanceOf(IllegalArgumentException.class);
		assertThat(new com.deckbuilder.mtgdeckbuilder.application.tagging.TaggingCardPage(
				java.util.List.of(), null, false).hasMore()).isFalse();
	}
}
