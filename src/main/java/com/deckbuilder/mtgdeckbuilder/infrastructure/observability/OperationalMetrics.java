package com.deckbuilder.mtgdeckbuilder.infrastructure.observability;

import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Low-volume operational gauges exposed through the admin-only Prometheus
 * endpoint. Queries read only timestamps/counts and never include customer data.
 */
@Component
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class OperationalMetrics {
	static final String RUNNING_TAGGING_RUNS = "tagging.runs.running";
	static final String LAST_COMPLETED_TAGGING_RUN = "tagging.runs.last.completed.timestamp.seconds";
	static final String LAST_FAILED_TAGGING_RUN = "tagging.runs.last.failed.timestamp.seconds";
	static final String LAST_CARD_IMPORT = "import.cards.last.updated.timestamp.seconds";
	static final String LAST_TAGGER_IMPORT = "import.tagger.last.completed.timestamp.seconds";

	private final JdbcTemplate jdbcTemplate;

	public OperationalMetrics(MeterRegistry meterRegistry, JdbcTemplate jdbcTemplate) {
		this.jdbcTemplate = jdbcTemplate;
		meterRegistry.gauge(RUNNING_TAGGING_RUNS, this,
				metrics -> metrics.query("SELECT count(*) FROM tagging_runs WHERE status = 'running'"));
		meterRegistry.gauge(LAST_COMPLETED_TAGGING_RUN, this,
				metrics -> metrics.query(
						"SELECT EXTRACT(EPOCH FROM max(completed_at)) FROM tagging_runs WHERE status = 'completed'"));
		meterRegistry.gauge(LAST_FAILED_TAGGING_RUN, this,
				metrics -> metrics.query(
						"SELECT EXTRACT(EPOCH FROM max(completed_at)) FROM tagging_runs WHERE status = 'failed'"));
		meterRegistry.gauge(LAST_CARD_IMPORT, this,
				metrics -> metrics.query(
						"SELECT EXTRACT(EPOCH FROM max(COALESCE(updated_at, imported_at))) FROM cards"));
		meterRegistry.gauge(LAST_TAGGER_IMPORT, this,
				metrics -> metrics.query(
						"SELECT EXTRACT(EPOCH FROM max(completed_at)) FROM tagger_import_runs WHERE status = 'complete'"));
	}

	private double query(String sql) {
		try {
			final Number value = this.jdbcTemplate.queryForObject(sql, Number.class);
			return value == null ? 0d : value.doubleValue();
		} catch (RuntimeException exception) {
			// A scrape must not fail the monitoring endpoint when the database is unavailable.
			return Double.NaN;
		}
	}
}
