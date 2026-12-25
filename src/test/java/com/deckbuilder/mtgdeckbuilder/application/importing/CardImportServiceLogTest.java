package com.deckbuilder.mtgdeckbuilder.application.importing;

import com.deckbuilder.mtgdeckbuilder.importer.ImportOptions;
import com.deckbuilder.mtgdeckbuilder.infrastructure.importer.CardImportDao;
import com.deckbuilder.mtgdeckbuilder.infrastructure.importer.RulingImportDao;
import com.deckbuilder.mtgdeckbuilder.infrastructure.importer.ScryfallBulkReader;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.PlatformTransactionManager;

import javax.sql.DataSource;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CardImportServiceLogTest {

	@TempDir
	Path tempDir;

	@Test
	void doesNotLogMalformedInputOrFailureDetails() throws Exception {
		final String sentinel = "request-body-secret-sentinel";
		final Path file = Files.writeString(this.tempDir.resolve("fixture.jsonl"), "{}");
		final ImportOptions options = new ImportOptions();
		options.setFile(file);

		final CardImportDao cardDao = mock(CardImportDao.class);
		final RulingImportDao rulingDao = mock(RulingImportDao.class);
		final ScryfallBulkReader reader = mock(ScryfallBulkReader.class);
		final DataSource dataSource = mock(DataSource.class);
		final Connection connection = mock(Connection.class);
		final PreparedStatement statement = mock(PreparedStatement.class);
		final ResultSet resultSet = mock(ResultSet.class);
		when(dataSource.getConnection()).thenReturn(connection);
		when(connection.prepareStatement(anyString())).thenReturn(statement);
		when(statement.executeQuery()).thenReturn(resultSet);
		when(resultSet.next()).thenReturn(true);
		when(resultSet.getBoolean(1)).thenReturn(true);
		when(reader.lines(file)).thenReturn(Stream.of("{}"));
		when(reader.parse("{}")).thenThrow(new IllegalArgumentException(sentinel));

		final CardImportService service = new CardImportService(cardDao, rulingDao, reader, dataSource,
				mock(PlatformTransactionManager.class));
		final Logger logger = (Logger) LoggerFactory.getLogger(CardImportService.class);
		final ListAppender<ILoggingEvent> appender = new ListAppender<>();
		appender.setContext((LoggerContext) LoggerFactory.getILoggerFactory());
		appender.start();
		logger.addAppender(appender);

		try {
			assertThat(service.importAll(options).cardsFailed()).isEqualTo(1);
			assertThat(appender.list).allSatisfy(event -> {
				assertThat(event.getFormattedMessage()).doesNotContain(sentinel);
				assertThat(event.getThrowableProxy()).isNull();
			});
		} finally {
			logger.detachAppender(appender);
			appender.stop();
		}
	}
}
