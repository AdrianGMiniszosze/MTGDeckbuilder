package com.deckbuilder.mtgdeckbuilder.integration;

import com.deckbuilder.mtgdeckbuilder.infrastructure.security.AuthRateLimitBucketCleanup;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.AuthRateLimitProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Auth rate-limit bucket cleanup integration tests")
@Transactional
class AuthRateLimitBucketCleanupIntegrationTest extends PostgresIntegrationTest {

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Test
	@DisplayName("Should delete only buckets older than the configured retention")
	void shouldDeleteExpiredBuckets() {
		final String expired = "expired-" + UUID.randomUUID();
		final String fresh = "fresh-" + UUID.randomUUID();
		final Instant now = Instant.parse("2026-01-01T12:00:00Z");
		this.jdbcTemplate.update("""
				INSERT INTO auth_rate_limit_buckets(bucket_key, window_start_epoch, request_count, updated_at)
				VALUES (?, 1, 1, ?), (?, 2, 1, ?)
				""", expired, Timestamp.from(now.minus(Duration.ofHours(13))),
				fresh, Timestamp.from(now.minus(Duration.ofHours(11))));
		final AuthRateLimitProperties properties = new AuthRateLimitProperties();
		properties.setBucketRetention(Duration.ofHours(12));
		final AuthRateLimitBucketCleanup cleanup = new AuthRateLimitBucketCleanup(this.jdbcTemplate, properties,
				Clock.fixed(now, ZoneOffset.UTC));

		cleanup.removeExpiredBuckets();

		assertThat(this.jdbcTemplate.queryForObject(
				"SELECT COUNT(*) FROM auth_rate_limit_buckets WHERE bucket_key = ?", Integer.class, expired)).isZero();
		assertThat(this.jdbcTemplate.queryForObject(
				"SELECT COUNT(*) FROM auth_rate_limit_buckets WHERE bucket_key = ?", Integer.class, fresh)).isEqualTo(1);
	}
}
