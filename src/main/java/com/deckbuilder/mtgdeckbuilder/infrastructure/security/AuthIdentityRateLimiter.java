package com.deckbuilder.mtgdeckbuilder.infrastructure.security;

import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.RateLimitExceededException;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.stereotype.Component;

import java.util.Locale;

@Component
@RequiredArgsConstructor
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class AuthIdentityRateLimiter {

	private final AuthRateLimitService rateLimitService;
	private final AuthRateLimitProperties properties;

	public void checkLogin(String identifier) {
		if (!this.properties.isEnabled()) {
			return;
		}
		final AuthRateLimitDecision decision = this.rateLimitService.consumeIdentity(AuthRateLimitEndpoint.LOGIN,
				normalize(identifier), this.properties.identityRuleFor(AuthRateLimitEndpoint.LOGIN));
		if (!decision.allowed()) {
			throw new RateLimitExceededException(decision.retryAfterSeconds());
		}
	}

	public boolean allowEmailAction(AuthRateLimitEndpoint endpoint, String email) {
		if (endpoint != AuthRateLimitEndpoint.EMAIL_RESEND
				&& endpoint != AuthRateLimitEndpoint.PASSWORD_RESET_REQUEST) {
			throw new IllegalArgumentException("Endpoint has no email identity rate limit: " + endpoint);
		}
		if (!this.properties.isEnabled()) {
			return true;
		}
		return this.rateLimitService.consumeIdentity(endpoint, normalize(email),
				this.properties.identityRuleFor(endpoint)).allowed();
	}

	private static String normalize(String identity) {
		return identity == null ? "" : identity.trim().toLowerCase(Locale.ROOT);
	}
}
