package com.deckbuilder.mtgdeckbuilder.infrastructure.security;

import com.deckbuilder.mtgdeckbuilder.infrastructure.AuthEmailOutboxRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.AuthEmailOutboxStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("Authentication Email Outbox State Service Tests")
class AuthEmailOutboxStateServiceTest {

	@Test
	@DisplayName("Should reject completion for a missing claimed message")
	void shouldRejectMissingClaim() {
		final AuthEmailOutboxRepository repository = mock(AuthEmailOutboxRepository.class);
		when(repository.findById(404L)).thenReturn(Optional.empty());
		final AuthEmailOutboxStateService service = new AuthEmailOutboxStateService(repository,
				new AuthEmailOutboxProperties(), Clock.systemUTC());

		assertThatThrownBy(() -> service.failed(404L))
				.isInstanceOf(IllegalStateException.class)
				.hasMessage("Claimed authentication email is missing");
	}

	@Test
	@DisplayName("Should purge dead rows older than the configured retention")
	void shouldPurgeDeadRowsWithRetentionCutoff() {
		final AuthEmailOutboxRepository repository = mock(AuthEmailOutboxRepository.class);
		final Instant now = Instant.parse("2026-12-28T10:00:00Z");
		final AuthEmailOutboxProperties properties = new AuthEmailOutboxProperties();
		properties.setDeadRetention(Duration.ofDays(7));
		final LocalDateTime cutoff = LocalDateTime.ofInstant(now.minus(Duration.ofDays(7)), ZoneOffset.UTC);
		when(repository.deleteByStatusAndCreatedAtBefore(AuthEmailOutboxStatus.DEAD, cutoff)).thenReturn(3);
		final AuthEmailOutboxStateService service = new AuthEmailOutboxStateService(repository, properties,
				Clock.fixed(now, ZoneOffset.UTC));

		assertThat(service.purgeDead()).isEqualTo(3);
		verify(repository).deleteByStatusAndCreatedAtBefore(AuthEmailOutboxStatus.DEAD, cutoff);
	}

	@Test
	@DisplayName("Should count normal failures once and reschedule with backoff")
	void shouldCountNormalFailureOnceAndReschedule() {
		final AuthEmailOutboxRepository repository = mock(AuthEmailOutboxRepository.class);
		final Instant now = Instant.parse("2026-12-28T10:00:00Z");
		final AuthEmailOutboxProperties properties = new AuthEmailOutboxProperties();
		properties.setMaxAttempts(4);
		properties.setInitialRetryDelay(Duration.ofSeconds(30));
		final var entity = new com.deckbuilder.mtgdeckbuilder.infrastructure.model.AuthEmailOutboxEntity();
		entity.setAttemptCount(0);
		entity.setLockedUntil(LocalDateTime.ofInstant(now, ZoneOffset.UTC));
		when(repository.findById(9L)).thenReturn(Optional.of(entity));
		final AuthEmailOutboxStateService service = new AuthEmailOutboxStateService(repository, properties,
				Clock.fixed(now, ZoneOffset.UTC));

		service.failed(9L);

		assertThat(entity.getAttemptCount()).isEqualTo(1);
		assertThat(entity.getStatus()).isEqualTo(AuthEmailOutboxStatus.PENDING);
		assertThat(entity.getLockedUntil()).isNull();
		assertThat(entity.getNextAttemptAt()).isEqualTo(LocalDateTime.ofInstant(now.plusSeconds(30), ZoneOffset.UTC));
	}

	@Test
	@DisplayName("Should not double count a recovered lease attempt when its delivery fails")
	void shouldNotDoubleCountRecoveredLeaseFailure() {
		final AuthEmailOutboxRepository repository = mock(AuthEmailOutboxRepository.class);
		final Instant now = Instant.parse("2026-12-28T10:00:00Z");
		final AuthEmailOutboxProperties properties = new AuthEmailOutboxProperties();
		properties.setMaxAttempts(4);
		properties.setInitialRetryDelay(Duration.ofSeconds(30));
		final var entity = new com.deckbuilder.mtgdeckbuilder.infrastructure.model.AuthEmailOutboxEntity();
		entity.setStatus(AuthEmailOutboxStatus.PROCESSING);
		entity.setAttemptCount(2);
		entity.setLockedUntil(LocalDateTime.ofInstant(now.plusSeconds(30), ZoneOffset.UTC));
		when(repository.findById(10L)).thenReturn(Optional.of(entity));
		final AuthEmailOutboxStateService service = new AuthEmailOutboxStateService(repository, properties,
				Clock.fixed(now, ZoneOffset.UTC));

		service.failed(10L, true);

		assertThat(entity.getAttemptCount()).isEqualTo(2);
		assertThat(entity.getStatus()).isEqualTo(AuthEmailOutboxStatus.PENDING);
		assertThat(entity.getLockedUntil()).isNull();
		assertThat(entity.getNextAttemptAt()).isEqualTo(LocalDateTime.ofInstant(now.plusSeconds(60), ZoneOffset.UTC));
	}

	@Test
	@DisplayName("Should scrub payload and mark dead when failure reaches max attempts")
	void shouldScrubDeadWhenFailureExhaustsAttempts() {
		final AuthEmailOutboxRepository repository = mock(AuthEmailOutboxRepository.class);
		final Instant now = Instant.parse("2026-12-28T10:00:00Z");
		final AuthEmailOutboxProperties properties = new AuthEmailOutboxProperties();
		properties.setMaxAttempts(2);
		final var entity = new com.deckbuilder.mtgdeckbuilder.infrastructure.model.AuthEmailOutboxEntity();
		entity.setAttemptCount(1);
		entity.setRecipient("user@example.test");
		entity.setEncryptedToken("cipher".getBytes(java.nio.charset.StandardCharsets.UTF_8));
		entity.setTokenExpiresAt(LocalDateTime.ofInstant(now, ZoneOffset.UTC).plusMinutes(10));
		when(repository.findById(11L)).thenReturn(Optional.of(entity));
		final AuthEmailOutboxStateService service = new AuthEmailOutboxStateService(repository, properties,
				Clock.fixed(now, ZoneOffset.UTC));

		service.failed(11L);

		assertThat(entity.getAttemptCount()).isEqualTo(2);
		assertThat(entity.getStatus()).isEqualTo(AuthEmailOutboxStatus.DEAD);
		assertThat(entity.getRecipient()).isNull();
		assertThat(entity.getEncryptedToken()).isNull();
		assertThat(entity.getTokenExpiresAt()).isNull();
		assertThat(entity.getLockedUntil()).isNull();
	}

	@Test
	@DisplayName("Should renew leases with the configured lease window")
	void shouldRenewLeases() {
		final AuthEmailOutboxRepository repository = mock(AuthEmailOutboxRepository.class);
		final Instant now = Instant.parse("2026-12-28T10:00:00Z");
		final AuthEmailOutboxProperties properties = new AuthEmailOutboxProperties();
		properties.setLeaseDuration(Duration.ofSeconds(45));
		final AuthEmailOutboxStateService service = new AuthEmailOutboxStateService(repository, properties,
				Clock.fixed(now, ZoneOffset.UTC));
		final List<Long> ids = List.of(1L, 2L);

		service.renewLeases(ids);

		verify(repository).renewLeases(ids, AuthEmailOutboxStatus.PROCESSING,
				LocalDateTime.ofInstant(now.plusSeconds(45), ZoneOffset.UTC));
	}
}
