package com.deckbuilder.mtgdeckbuilder.importer;

import com.deckbuilder.mtgdeckbuilder.application.importing.CardImportService;
import com.deckbuilder.mtgdeckbuilder.application.importing.ImportSummary;
import com.deckbuilder.mtgdeckbuilder.application.importing.TaggerImportService;
import com.deckbuilder.mtgdeckbuilder.application.importing.TaggerImportSummary;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("Scryfall import runner")
class ScryfallImportRunnerTest {

	private final ImportOptions options = new ImportOptions();
	private final CardImportService service = mock(CardImportService.class);
	private final TaggerImportService taggerService = mock(TaggerImportService.class);

	@TempDir
	Path tempDir;

	@BeforeEach
	void setUp() throws Exception {
		this.options.setFile(Files.writeString(this.tempDir.resolve("cards.jsonl"), "{}"));
	}

	@Test
	@DisplayName("Should exit 0 when every row was imported")
	void shouldExitZeroOnSuccess() throws Exception {
		when(service.importAll(options)).thenReturn(summary(0, 0));
		final AtomicInteger code = new AtomicInteger(-1);

		new ScryfallImportRunner(options, service, taggerService, code::set).run(null);

		assertThat(code).hasValue(0);
	}

	@Test
	@DisplayName("Should exit 1 when some row failed")
	void shouldExitOneOnRowFailures() throws Exception {
		when(service.importAll(options)).thenReturn(summary(1, 0));
		final AtomicInteger code = new AtomicInteger(-1);

		new ScryfallImportRunner(options, service, taggerService, code::set).run(null);

		assertThat(code).hasValue(1);
	}

	@Test
	@DisplayName("Should exit 2 when the import cannot start or finish")
	void shouldExitTwoOnException() throws Exception {
		when(service.importAll(options)).thenThrow(new IOException("runner-secret-sentinel"));
		final AtomicInteger code = new AtomicInteger(-1);
		final Logger logger = (Logger) LoggerFactory.getLogger(ScryfallImportRunner.class);
		final ListAppender<ILoggingEvent> appender = appender(logger);

		try {
			new ScryfallImportRunner(options, service, taggerService, code::set).run(null);

			assertThat(code).hasValue(2);
			assertThat(appender.list).allSatisfy(event -> {
				assertThat(event.getFormattedMessage()).doesNotContain("runner-secret-sentinel");
				assertThat(event.getThrowableProxy()).isNull();
			});
		} finally {
			logger.detachAppender(appender);
			appender.stop();
		}
	}

	@Test
	@DisplayName("Should report success when no row failed")
	void shouldReportNoFailures() {
		assertThat(summary(0, 0).hasFailures()).isFalse();
	}

	@Test
	@DisplayName("Should run Tagger alone without requiring the card bulk")
	void shouldRunTaggerOnly() throws Exception {
		final Path tags = Files.writeString(this.tempDir.resolve("oracle-tags.json"), "[]");
		this.options.setFile(null);
		this.options.setOracleTags(tags);
		when(this.taggerService.importFile(tags, 500, ImportOptions.DEFAULT_ORACLE_TAGS_MAX_BYTES,
				ImportOptions.DEFAULT_ORACLE_TAGS_MAX_ERRORS))
				.thenReturn(new TaggerImportSummary("a".repeat(64), 1L, 1, 1,
						0, 0, 0, false, List.of()));
		final AtomicInteger code = new AtomicInteger(-1);

		new ScryfallImportRunner(this.options, this.service, this.taggerService, code::set).run(null);

		assertThat(code).hasValue(0);
		verify(this.taggerService).importFile(tags, 500, ImportOptions.DEFAULT_ORACLE_TAGS_MAX_BYTES,
				ImportOptions.DEFAULT_ORACLE_TAGS_MAX_ERRORS);
		verify(this.service, never()).importAll(this.options);
	}

	@Test
	@DisplayName("Should exit 1 when Tagger rows fail validation")
	void shouldExitOneOnTaggerValidationFailures() throws Exception {
		final Path tags = Files.writeString(this.tempDir.resolve("oracle-tags.json"), "[]");
		this.options.setOracleTags(tags);
		when(this.service.importAll(this.options)).thenReturn(summary(0, 0));
		when(this.taggerService.importFile(tags, 500, ImportOptions.DEFAULT_ORACLE_TAGS_MAX_BYTES,
				ImportOptions.DEFAULT_ORACLE_TAGS_MAX_ERRORS))
				.thenReturn(new TaggerImportSummary("a".repeat(64), 1L, 0, 0,
						0, 0, 1, false, List.of("request-body-secret-sentinel")));
		final AtomicInteger code = new AtomicInteger(-1);
		final Logger logger = (Logger) LoggerFactory.getLogger(ScryfallImportRunner.class);
		final ListAppender<ILoggingEvent> appender = appender(logger);

		try {
			new ScryfallImportRunner(this.options, this.service, this.taggerService, code::set).run(null);

			assertThat(code).hasValue(1);
			assertThat(appender.list).allSatisfy(event ->
					assertThat(event.getFormattedMessage()).doesNotContain("request-body-secret-sentinel"));
			verify(this.taggerService).importFile(tags, 500, ImportOptions.DEFAULT_ORACLE_TAGS_MAX_BYTES,
					ImportOptions.DEFAULT_ORACLE_TAGS_MAX_ERRORS);
		} finally {
			logger.detachAppender(appender);
			appender.stop();
		}
	}

	@Test
	@DisplayName("Should return configuration exit code when Tagger service is unavailable")
	void shouldExitTwoWhenTaggerServiceIsMissing() throws Exception {
		final Path tags = Files.writeString(this.tempDir.resolve("oracle-tags.json"), "[]");
		this.options.setOracleTags(tags);
		when(this.service.importAll(this.options)).thenReturn(summary(0, 0));
		final AtomicInteger code = new AtomicInteger(-1);

		new ScryfallImportRunner(this.options, this.service, code::set).run(null);

		assertThat(code).hasValue(2);
		verify(this.service).importAll(this.options);
	}

	private static ImportSummary summary(int cardsFailed, int rulingsFailed) {
		return new ImportSummary(1, 2, 3, cardsFailed, 4, 3, 5, 6, 7, rulingsFailed,
				false, false, false, Duration.ofMillis(12));
	}

	private static ListAppender<ILoggingEvent> appender(Logger logger) {
		final ListAppender<ILoggingEvent> appender = new ListAppender<>();
		appender.setContext((LoggerContext) LoggerFactory.getILoggerFactory());
		appender.start();
		logger.addAppender(appender);
		return appender;
	}
}
