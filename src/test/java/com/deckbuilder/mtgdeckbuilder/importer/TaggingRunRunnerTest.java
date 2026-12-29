package com.deckbuilder.mtgdeckbuilder.importer;

import com.deckbuilder.mtgdeckbuilder.application.tagging.TaggingBatchService;
import com.deckbuilder.mtgdeckbuilder.application.tagging.TaggingClientDisabledException;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingRunSummary;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;
import org.slf4j.LoggerFactory;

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
		when(broken.execute(any())).thenThrow(new IllegalStateException("tagging-secret-sentinel"));
		final List<Integer> brokenExits = new ArrayList<>();
		final Logger logger = (Logger) LoggerFactory.getLogger(TaggingRunRunner.class);
		final ListAppender<ILoggingEvent> appender = new ListAppender<>();
		appender.setContext((LoggerContext) LoggerFactory.getILoggerFactory());
		appender.start();
		logger.addAppender(appender);
		try {
			new TaggingRunRunner(new TaggingOptions(), broken, brokenExits::add)
					.run(new DefaultApplicationArguments());
			assertThat(brokenExits).containsExactly(2);
			assertThat(appender.list).allSatisfy(event -> {
				assertThat(event.getFormattedMessage()).doesNotContain("tagging-secret-sentinel");
				assertThat(event.getThrowableProxy()).isNull();
			});
		} finally {
			logger.detachAppender(appender);
			appender.stop();
		}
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

	@Test
	void conflictingResumeAndRetryOptionsAbortBeforeCallingBatchService() {
		final TaggingBatchService service = mock(TaggingBatchService.class);
		final TaggingOptions options = new TaggingOptions();
		options.setRetryFailedRunId(java.util.UUID.randomUUID());
		options.setResumeRunId(java.util.UUID.randomUUID());
		final List<Integer> exits = new ArrayList<>();

		new TaggingRunRunner(options, service, exits::add).run(new DefaultApplicationArguments());

		assertThat(exits).containsExactly(2);
		org.mockito.Mockito.verifyNoInteractions(service);
	}
}
