package com.deckbuilder.mtgdeckbuilder.infrastructure.observability;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OperationalMetricsTest {
	@Test
	void registersOperationalGaugesAndReadsDatabaseValues() {
		final JdbcTemplate jdbc = mock(JdbcTemplate.class);
		when(jdbc.queryForObject(anyString(), eq(Number.class))).thenAnswer(invocation -> {
			final String sql = invocation.getArgument(0);
			if (sql.contains("status = 'running'")) {
				return 2L;
			}
			if (sql.contains("FROM cards")) {
				return 1_700_000_000L;
			}
			if (sql.contains("FROM tagger_import_runs")) {
				return 1_700_000_100L;
			}
			return 1_700_000_200L;
		});
		final SimpleMeterRegistry registry = new SimpleMeterRegistry();

		final OperationalMetrics metrics = new OperationalMetrics(registry, jdbc);

		assertThat(metrics).isNotNull();
		assertThat(registry.get(OperationalMetrics.RUNNING_TAGGING_RUNS).gauge().value()).isEqualTo(2d);
		assertThat(registry.get(OperationalMetrics.LAST_COMPLETED_TAGGING_RUN).gauge().value())
				.isEqualTo(1_700_000_200d);
		assertThat(registry.get(OperationalMetrics.LAST_FAILED_TAGGING_RUN).gauge().value())
				.isEqualTo(1_700_000_200d);
		assertThat(registry.get(OperationalMetrics.LAST_CARD_IMPORT).gauge().value())
				.isEqualTo(1_700_000_000d);
		assertThat(registry.get(OperationalMetrics.LAST_TAGGER_IMPORT).gauge().value())
				.isEqualTo(1_700_000_100d);
	}

	@Test
	void gaugesReturnNanWhenTheDatabaseCannotBeRead() {
		final JdbcTemplate jdbc = mock(JdbcTemplate.class);
		when(jdbc.queryForObject(anyString(), eq(Number.class))).thenThrow(new IllegalStateException("down"));
		final SimpleMeterRegistry registry = new SimpleMeterRegistry();

		final OperationalMetrics metrics = new OperationalMetrics(registry, jdbc);

		assertThat(metrics).isNotNull();
		assertThat(registry.get(OperationalMetrics.RUNNING_TAGGING_RUNS).gauge().value()).isNaN();
		assertThat(registry.get(OperationalMetrics.LAST_CARD_IMPORT).gauge().value()).isNaN();
	}
}
