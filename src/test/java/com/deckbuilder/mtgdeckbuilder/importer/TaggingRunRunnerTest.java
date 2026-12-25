package com.deckbuilder.mtgdeckbuilder.importer;

import com.deckbuilder.mtgdeckbuilder.application.tagging.TaggingBatchService;
import com.deckbuilder.mtgdeckbuilder.application.tagging.TaggingClientDisabledException;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingRunSummary;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TaggingRunRunnerTest {
	@Test
	void supportsProductionExitHandlerConstruction() {
		assertThat(new TaggingRunRunner(new TaggingOptions(), mock(TaggingBatchService.class))).isNotNull();
	}

	@Test
	void returnsSuccessWhenRunHasNoFailedCards() {
		final TaggingBatchService service = mock(TaggingBatchService.class);
		when(service.execute(any())).thenReturn(new TaggingRunSummary(null, 3, 1, 2, 0, 0, 10, null, null, null));
		final List<Integer> exits = new ArrayList<>();

		new TaggingRunRunner(new TaggingOptions(), service, exits::add)
				.run(new DefaultApplicationArguments());

		assertThat(exits).containsExactly(0);
	}

	@Test
	void returnsFailureWhenRunContainsFailedCards() {
		final TaggingBatchService service = mock(TaggingBatchService.class);
		when(service.execute(any())).thenReturn(new TaggingRunSummary(null, 3, 0, 1, 0, 2, 10, null, null, null));
		final List<Integer> exits = new ArrayList<>();

		new TaggingRunRunner(new TaggingOptions(), service, exits::add)
				.run(new DefaultApplicationArguments());

		assertThat(exits).containsExactly(1);
	}

	@Test
	void mapsDisabledClientAndUnexpectedFailuresToNonzeroExit() {
		final TaggingBatchService disabled = mock(TaggingBatchService.class);
		when(disabled.execute(any())).thenThrow(new TaggingClientDisabledException());
		final List<Integer> disabledExits = new ArrayList<>();
		new TaggingRunRunner(new TaggingOptions(), disabled, disabledExits::add)
				.run(new DefaultApplicationArguments());
		assertThat(disabledExits).containsExactly(2);

		final TaggingBatchService broken = mock(TaggingBatchService.class);
		when(broken.execute(any())).thenThrow(new IllegalStateException("fixture failure"));
		final List<Integer> brokenExits = new ArrayList<>();
		new TaggingRunRunner(new TaggingOptions(), broken, brokenExits::add)
				.run(new DefaultApplicationArguments());
		assertThat(brokenExits).containsExactly(2);
	}

	@Test
	void invalidOptionsAbortBeforeCallingBatchService() {
		final TaggingBatchService service = mock(TaggingBatchService.class);
		final TaggingOptions options = new TaggingOptions();
		options.setLimit(0);
		final List<Integer> exits = new ArrayList<>();

		new TaggingRunRunner(options, service, exits::add).run(new DefaultApplicationArguments());

		assertThat(exits).containsExactly(2);
		org.mockito.Mockito.verifyNoInteractions(service);
	}
}
