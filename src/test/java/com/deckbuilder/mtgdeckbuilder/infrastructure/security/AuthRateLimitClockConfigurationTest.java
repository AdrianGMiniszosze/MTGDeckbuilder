package com.deckbuilder.mtgdeckbuilder.infrastructure.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;

import java.time.Clock;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Shared Clock Configuration Tests")
class AuthRateLimitClockConfigurationTest {

	private final ApplicationContextRunner nonWebContext = new ApplicationContextRunner()
		.withUserConfiguration(AuthRateLimitClockConfiguration.class);

	private final WebApplicationContextRunner webContext = new WebApplicationContextRunner()
		.withUserConfiguration(AuthRateLimitClockConfiguration.class);

	@Test
	@DisplayName("Should expose one UTC clock in web and non-web contexts")
	void shouldExposeUtcClockInWebAndNonWebContexts() {
		this.nonWebContext.run(context -> {
			assertThat(context).hasSingleBean(Clock.class);
			assertThat(context.getBean(Clock.class).getZone()).isEqualTo(ZoneOffset.UTC);
		});
		this.webContext.run(context -> {
			assertThat(context).hasSingleBean(Clock.class);
			assertThat(context.getBean(Clock.class).getZone()).isEqualTo(ZoneOffset.UTC);
		});
	}

}
