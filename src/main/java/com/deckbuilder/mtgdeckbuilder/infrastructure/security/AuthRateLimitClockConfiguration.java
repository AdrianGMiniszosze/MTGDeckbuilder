package com.deckbuilder.mtgdeckbuilder.infrastructure.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
public class AuthRateLimitClockConfiguration {

	@Bean
	public Clock authRateLimitClock() {
		return Clock.systemUTC();
	}
}
