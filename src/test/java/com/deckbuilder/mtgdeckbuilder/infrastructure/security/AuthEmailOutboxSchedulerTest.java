package com.deckbuilder.mtgdeckbuilder.infrastructure.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

@DisplayName("Authentication Email Outbox Scheduler Tests")
class AuthEmailOutboxSchedulerTest {

	@Test
	@DisplayName("Should trigger the outbox worker")
	void shouldPollWorker() {
		final AuthEmailOutboxWorker worker = mock(AuthEmailOutboxWorker.class);

		new AuthEmailOutboxScheduler(worker).poll();

		verify(worker).processDueMessages();
	}
}
