package com.deckbuilder.mtgdeckbuilder.infrastructure.security;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import java.time.Duration;

/**
 * Per-peer application throttles. The MVC interceptor consumes them after route
 * resolution but before request-body parsing; identity buckets are consumed by
 * {@link AuthIdentityRateLimiter}.
 */
@Component
@ConfigurationProperties(prefix = "app.security.rate-limit")
@Data
public class AuthRateLimitProperties {

	private boolean enabled = true;

	private int loginLimit = 20;
	private Duration loginWindow = Duration.ofMinutes(5);

	private int registerLimit = 10;
	private Duration registerWindow = Duration.ofHours(1);

	private int refreshLimit = 60;
	private Duration refreshWindow = Duration.ofMinutes(5);

	private int loginIdentityLimit = 5;
	private Duration loginIdentityWindow = Duration.ofMinutes(15);

	private int emailVerifyLimit = 20;
	private Duration emailVerifyWindow = Duration.ofHours(1);

	private int emailResendLimit = 5;
	private Duration emailResendWindow = Duration.ofHours(1);

	private int emailResendIdentityLimit = 3;
	private Duration emailResendIdentityWindow = Duration.ofHours(1);

	private int passwordResetRequestLimit = 5;
	private Duration passwordResetRequestWindow = Duration.ofHours(1);

	private int passwordResetRequestIdentityLimit = 3;
	private Duration passwordResetRequestIdentityWindow = Duration.ofHours(1);

	private int passwordResetLimit = 10;
	private Duration passwordResetWindow = Duration.ofHours(1);

	private int passwordChangeLimit = 10;
	private Duration passwordChangeWindow = Duration.ofHours(1);

	private int emailChangeLimit = 5;
	private Duration emailChangeWindow = Duration.ofHours(1);

	private int emailChangeConfirmLimit = 20;
	private Duration emailChangeConfirmWindow = Duration.ofHours(1);

	private int shareLinkCreateLimit = 20;
	private Duration shareLinkCreateWindow = Duration.ofHours(1);

	private int shareLinkListLimit = 60;
	private Duration shareLinkListWindow = Duration.ofHours(1);

	private int shareLinkRevokeLimit = 30;
	private Duration shareLinkRevokeWindow = Duration.ofHours(1);

	private int sharedDeckReadLimit = 120;
	private Duration sharedDeckReadWindow = Duration.ofMinutes(5);

	private int sharedDeckCopyLimit = 20;
	private Duration sharedDeckCopyWindow = Duration.ofHours(1);

	private int deckImportUrlLimit = 20;
	private Duration deckImportUrlWindow = Duration.ofHours(1);

	private int cardSearchLimit = 120;
	private Duration cardSearchWindow = Duration.ofMinutes(5);

	private int deckListLimit = 60;
	private Duration deckListWindow = Duration.ofMinutes(5);

	private int deckValidationLimit = 60;
	private Duration deckValidationWindow = Duration.ofMinutes(5);

	private int deckTextImportLimit = 20;
	private Duration deckTextImportWindow = Duration.ofMinutes(5);

	private int collectionReadLimit = 120;
	private Duration collectionReadWindow = Duration.ofMinutes(5);

	private int collectionWriteLimit = 60;
	private Duration collectionWriteWindow = Duration.ofMinutes(5);

	private Duration bucketRetention = Duration.ofDays(1);

	@PostConstruct
	void validate() {
		for (AuthRateLimitEndpoint endpoint : AuthRateLimitEndpoint.values()) {
			ruleFor(endpoint);
		}
		identityRuleFor(AuthRateLimitEndpoint.LOGIN);
		identityRuleFor(AuthRateLimitEndpoint.EMAIL_RESEND);
		identityRuleFor(AuthRateLimitEndpoint.PASSWORD_RESET_REQUEST);
		if (this.bucketRetention == null || this.bucketRetention.isNegative()
				|| this.bucketRetention.isZero()) {
			throw new IllegalArgumentException("Rate-limit bucket retention must be positive");
		}
	}

	public Rule ruleFor(AuthRateLimitEndpoint endpoint) {
		return switch (endpoint) {
			case LOGIN -> new Rule(this.loginLimit, this.loginWindow);
			case REGISTER -> new Rule(this.registerLimit, this.registerWindow);
			case REFRESH -> new Rule(this.refreshLimit, this.refreshWindow);
			case EMAIL_VERIFY -> new Rule(this.emailVerifyLimit, this.emailVerifyWindow);
			case EMAIL_RESEND -> new Rule(this.emailResendLimit, this.emailResendWindow);
			case PASSWORD_RESET_REQUEST -> new Rule(this.passwordResetRequestLimit, this.passwordResetRequestWindow);
			case PASSWORD_RESET -> new Rule(this.passwordResetLimit, this.passwordResetWindow);
			case PASSWORD_CHANGE -> new Rule(this.passwordChangeLimit, this.passwordChangeWindow);
			case EMAIL_CHANGE -> new Rule(this.emailChangeLimit, this.emailChangeWindow);
			case EMAIL_CHANGE_CONFIRM -> new Rule(this.emailChangeConfirmLimit, this.emailChangeConfirmWindow);
			case SHARE_LINK_CREATE -> new Rule(this.shareLinkCreateLimit, this.shareLinkCreateWindow);
			case SHARE_LINK_LIST -> new Rule(this.shareLinkListLimit, this.shareLinkListWindow);
			case SHARE_LINK_REVOKE -> new Rule(this.shareLinkRevokeLimit, this.shareLinkRevokeWindow);
			case SHARED_DECK_READ -> new Rule(this.sharedDeckReadLimit, this.sharedDeckReadWindow);
			case SHARED_DECK_COPY -> new Rule(this.sharedDeckCopyLimit, this.sharedDeckCopyWindow);
			case DECK_IMPORT_URL -> new Rule(this.deckImportUrlLimit, this.deckImportUrlWindow);
			case CARD_LIST, CARD_SEARCH -> new Rule(this.cardSearchLimit, this.cardSearchWindow);
			case DECK_LIST, DECK_SUMMARIES -> new Rule(this.deckListLimit, this.deckListWindow);
			case DECK_VALIDATION -> new Rule(this.deckValidationLimit, this.deckValidationWindow);
			case DECK_IMPORT -> new Rule(this.deckTextImportLimit, this.deckTextImportWindow);
			case COLLECTION_READ -> new Rule(this.collectionReadLimit, this.collectionReadWindow);
			case COLLECTION_ADD, COLLECTION_UPDATE, COLLECTION_DELETE ->
					new Rule(this.collectionWriteLimit, this.collectionWriteWindow);
		};
	}

	public Rule identityRuleFor(AuthRateLimitEndpoint endpoint) {
		return switch (endpoint) {
			case LOGIN -> new Rule(this.loginIdentityLimit, this.loginIdentityWindow);
			case EMAIL_RESEND -> new Rule(this.emailResendIdentityLimit, this.emailResendIdentityWindow);
			case PASSWORD_RESET_REQUEST -> new Rule(this.passwordResetRequestIdentityLimit,
					this.passwordResetRequestIdentityWindow);
			default -> throw new IllegalArgumentException("Endpoint has no identity rate limit: " + endpoint);
		};
	}

	public record Rule(int maxRequests, Duration window) {
		public Rule {
			if (maxRequests < 1) {
				throw new IllegalArgumentException("Rate-limit maxRequests must be positive");
			}
			if (window == null || window.isNegative() || window.isZero() || window.toSeconds() < 1) {
				throw new IllegalArgumentException("Rate-limit window must be at least one second");
			}
		}
	}
}
