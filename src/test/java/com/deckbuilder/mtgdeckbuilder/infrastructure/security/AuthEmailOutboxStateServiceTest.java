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
}
