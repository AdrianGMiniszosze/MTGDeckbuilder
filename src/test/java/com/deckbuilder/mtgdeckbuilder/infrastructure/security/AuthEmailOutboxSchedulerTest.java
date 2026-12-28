package com.deckbuilder.mtgdeckbuilder.infrastructure.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

@DisplayName("Authentication Email Outbox Scheduler Tests")
class AuthEmailOutboxSchedulerTest {

	@Test
	@DisplayName("Should trigger the outbox worker and dead-row purge")
	void shouldPollWorker() {
		final AuthEmailOutboxWorker worker = mock(AuthEmailOutboxWorker.class);
		final AuthEmailOutboxStateService stateService = mock(AuthEmailOutboxStateService.class);
		final AuthEmailOutboxScheduler scheduler = new AuthEmailOutboxScheduler(worker, stateService);

		scheduler.poll();
		scheduler.purge();

		verify(worker).processDueMessages();
		verify(stateService).purgeDead();
	}
}
