package com.deckbuilder.mtgdeckbuilder.infrastructure.security;

import com.deckbuilder.mtgdeckbuilder.infrastructure.AuthEmailOutboxRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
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
}
