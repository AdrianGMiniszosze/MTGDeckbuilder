package com.deckbuilder.mtgdeckbuilder.importer;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TaggingOptionsTest {
	@Test
	void defaultsToBoundedDryRunPilotAndConvertsOptionsToRunRequest() {
		final TaggingOptions options = new TaggingOptions();
		assertThat(options.getMode()).isEqualTo("pilot");
		assertThat(options.isDryRun()).isTrue();
		assertThat(options.getLimit()).isEqualTo(25);
		assertThat(options.getRetryFailedRunId()).isNull();
		assertThat(options.getResumeRunId()).isNull();
		assertThat(options.toRequest().dryRun()).isTrue();

		final var retryRunId = java.util.UUID.randomUUID();
		final var resumeRunId = java.util.UUID.randomUUID();
		options.setMode("incremental");
		options.setDryRun(false);
		options.setLimit(1_000);
		options.setRetryFailedRunId(retryRunId);
		options.setResumeRunId(resumeRunId);
		assertThat(options.toRequest())
				.satisfies(request -> {
					assertThat(request.mode()).isEqualTo("incremental");
					assertThat(request.dryRun()).isFalse();
					assertThat(request.limit()).isEqualTo(1_000);
					assertThat(request.retryFailedRunId()).isEqualTo(retryRunId);
					assertThat(request.resumeRunId()).isEqualTo(resumeRunId);
				});
	}

	@Test
	void requiresBoundedPilotAndRejectsUnsupportedMode() {
		final TaggingOptions options = new TaggingOptions();
		options.setMode("pilot");
		options.setLimit(0);

		assertThatThrownBy(options::validate).isInstanceOf(IllegalArgumentException.class);
		options.setMode("unbounded");
		options.setLimit(25);
		assertThatThrownBy(options::validate).isInstanceOf(IllegalArgumentException.class);
		options.setMode("pilot");
		options.setLimit(null);
		assertThatThrownBy(options::validate).isInstanceOf(IllegalArgumentException.class);
		options.setMode(null);
		assertThatThrownBy(options::validate).isInstanceOf(IllegalArgumentException.class);
		options.setMode("full");
		options.setLimit(1_001);
		assertThatThrownBy(options::validate).isInstanceOf(IllegalArgumentException.class);
	}
}
