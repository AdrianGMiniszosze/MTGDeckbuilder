package com.deckbuilder.mtgdeckbuilder.infrastructure.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

@DisplayName("Rate Limit Web Configuration Tests")
class AuthRateLimitWebConfigurationTest {

	@Test
	@DisplayName("Should use a scheduler pool instead of a single shared thread")
	void shouldCreatePooledTaskScheduler() {
		final AuthRateLimitWebConfiguration configuration = new AuthRateLimitWebConfiguration(
				mock(AuthRateLimitInterceptor.class));

		final ThreadPoolTaskScheduler scheduler = configuration.taskScheduler();
		scheduler.initialize();
		try {
			assertThat(scheduler.getScheduledThreadPoolExecutor().getCorePoolSize()).isEqualTo(2);
		} finally {
			scheduler.shutdown();
		}
	}
}
