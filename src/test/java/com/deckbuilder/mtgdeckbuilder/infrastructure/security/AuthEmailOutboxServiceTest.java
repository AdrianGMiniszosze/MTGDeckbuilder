package com.deckbuilder.mtgdeckbuilder.infrastructure.security;

import com.deckbuilder.mtgdeckbuilder.infrastructure.AuthEmailOutboxRepository;
import com.deckbuilder.mtgdeckbuilder.model.AuthEmailMessageType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

@DisplayName("Authentication Email Outbox Service Tests")
class AuthEmailOutboxServiceTest {

	@Test
	@DisplayName("Should reject malformed queued email data without touching persistence or cipher")
	void shouldRejectInvalidMessage() {
		final AuthEmailOutboxRepository repository = mock(AuthEmailOutboxRepository.class);
		final AuthEmailOutboxTokenCipher cipher = mock(AuthEmailOutboxTokenCipher.class);
		final AuthEmailOutboxService service = new AuthEmailOutboxService(repository, cipher,
				new AuthEmailProperties(), Clock.systemUTC());

		assertThatThrownBy(() -> service.enqueue(null, "user@example.test", "token"))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> service.enqueue(AuthEmailMessageType.VERIFICATION, null, "token"))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> service.enqueue(AuthEmailMessageType.VERIFICATION, " ", "token"))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> service.enqueue(AuthEmailMessageType.VERIFICATION, "user@example.test", null))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> service.enqueue(AuthEmailMessageType.VERIFICATION, "user@example.test", " "))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> service.enqueue(AuthEmailMessageType.EMAIL_CHANGE_NOTICE,
				"user@example.test", "token")).isInstanceOf(IllegalArgumentException.class);

		verifyNoInteractions(repository, cipher);
	}
}
