package com.deckbuilder.mtgdeckbuilder.infrastructure.security;

import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.RateLimitExceededException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("Authentication identity rate limiter tests")
class AuthIdentityRateLimiterTest {

	@Mock
	private AuthRateLimitService rateLimitService;

	@Mock
	private AuthRateLimitProperties properties;

	@Test
	@DisplayName("Should normalize login identifiers before consuming identity cooldown")
	void shouldNormalizeLoginIdentifier() {
		final AuthIdentityRateLimiter limiter = new AuthIdentityRateLimiter(this.rateLimitService, this.properties);
		final AuthRateLimitProperties.Rule rule = new AuthRateLimitProperties.Rule(5, Duration.ofMinutes(15));
		when(this.properties.isEnabled()).thenReturn(true);
		when(this.properties.identityRuleFor(AuthRateLimitEndpoint.LOGIN)).thenReturn(rule);
		when(this.rateLimitService.consumeIdentity(AuthRateLimitEndpoint.LOGIN, "user@example.com", rule))
				.thenReturn(new AuthRateLimitDecision(true, 0, 1));

		limiter.checkLogin(" User@Example.com ");

		verify(this.rateLimitService).consumeIdentity(AuthRateLimitEndpoint.LOGIN, "user@example.com", rule);
	}

	@Test
	@DisplayName("Should normalize a missing login identifier to the empty identity")
	void shouldNormalizeNullLoginIdentifier() {
		final AuthIdentityRateLimiter limiter = new AuthIdentityRateLimiter(this.rateLimitService, this.properties);
		final AuthRateLimitProperties.Rule rule = new AuthRateLimitProperties.Rule(5, Duration.ofMinutes(15));
		when(this.properties.isEnabled()).thenReturn(true);
		when(this.properties.identityRuleFor(AuthRateLimitEndpoint.LOGIN)).thenReturn(rule);
		when(this.rateLimitService.consumeIdentity(AuthRateLimitEndpoint.LOGIN, "", rule))
				.thenReturn(new AuthRateLimitDecision(true, 0, 1));

		limiter.checkLogin(null);

		verify(this.rateLimitService).consumeIdentity(AuthRateLimitEndpoint.LOGIN, "", rule);
	}

	@Test
	@DisplayName("Should reject a login identity during its cooldown with the generic limit error")
	void shouldRejectCooledDownLogin() {
		final AuthIdentityRateLimiter limiter = new AuthIdentityRateLimiter(this.rateLimitService, this.properties);
		final AuthRateLimitProperties.Rule rule = new AuthRateLimitProperties.Rule(5, Duration.ofMinutes(15));
		when(this.properties.isEnabled()).thenReturn(true);
		when(this.properties.identityRuleFor(AuthRateLimitEndpoint.LOGIN)).thenReturn(rule);
		when(this.rateLimitService.consumeIdentity(AuthRateLimitEndpoint.LOGIN, "blocked", rule))
				.thenReturn(new AuthRateLimitDecision(false, 600, 6));

		assertThatThrownBy(() -> limiter.checkLogin("blocked"))
				.isInstanceOf(RateLimitExceededException.class)
				.hasMessage("Too many authentication requests. Retry later.");
	}

	@Test
	@DisplayName("Should suppress an email action without exposing identity throttling")
	void shouldReturnFalseForThrottledEmailAction() {
		final AuthIdentityRateLimiter limiter = new AuthIdentityRateLimiter(this.rateLimitService, this.properties);
		final AuthRateLimitProperties.Rule rule = new AuthRateLimitProperties.Rule(3, Duration.ofHours(1));
		when(this.properties.isEnabled()).thenReturn(true);
		when(this.properties.identityRuleFor(AuthRateLimitEndpoint.EMAIL_RESEND)).thenReturn(rule);
		when(this.rateLimitService.consumeIdentity(AuthRateLimitEndpoint.EMAIL_RESEND, "user@example.com", rule))
				.thenReturn(new AuthRateLimitDecision(false, 600, 4));

		assertThat(limiter.allowEmailAction(AuthRateLimitEndpoint.EMAIL_RESEND, " USER@example.com ")).isFalse();
		verify(this.rateLimitService).consumeIdentity(AuthRateLimitEndpoint.EMAIL_RESEND, "user@example.com", rule);
	}

	@Test
	@DisplayName("Should reject identity throttling for non-email-action endpoints")
	void shouldRejectUnsupportedEmailActionEndpoint() {
		final AuthIdentityRateLimiter limiter = new AuthIdentityRateLimiter(this.rateLimitService, this.properties);

		assertThatThrownBy(() -> limiter.allowEmailAction(AuthRateLimitEndpoint.LOGIN, "user@example.com"))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessage("Endpoint has no email identity rate limit: LOGIN");
	}

	@Test
	@DisplayName("Should honor the global rate-limit switch for identity buckets")
	void shouldSkipIdentityBucketsWhenRateLimitingIsDisabled() {
		final AuthIdentityRateLimiter limiter = new AuthIdentityRateLimiter(this.rateLimitService, this.properties);
		when(this.properties.isEnabled()).thenReturn(false);

		limiter.checkLogin("user@example.com");
		assertThat(limiter.allowEmailAction(AuthRateLimitEndpoint.EMAIL_RESEND, "user@example.com")).isTrue();

		org.mockito.Mockito.verifyNoInteractions(this.rateLimitService);
	}
}
