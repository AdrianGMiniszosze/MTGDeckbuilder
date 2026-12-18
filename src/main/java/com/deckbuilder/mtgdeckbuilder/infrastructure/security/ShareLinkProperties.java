package com.deckbuilder.mtgdeckbuilder.infrastructure.security;

import jakarta.annotation.PostConstruct;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Expiry and public URL configuration for private deck share links.
 */
@Component
@ConfigurationProperties(prefix = "app.private-links")
@Data
public class ShareLinkProperties {

	private int defaultTtlDays = 30;
	private int maxTtlDays = 365;

	/**
	 * Optional public base URL. When blank the service derives
	 * {@code <frontend-base-url>/shared/decks}.
	 */
	private String shareBaseUrl;

	@PostConstruct
	void validate() {
		if (this.defaultTtlDays < 1) {
			throw new IllegalArgumentException("Default share-link TTL must be at least one day");
		}
		if (this.maxTtlDays < this.defaultTtlDays) {
			throw new IllegalArgumentException("Maximum share-link TTL must be >= default TTL");
		}
		if (this.maxTtlDays > 3650) {
			throw new IllegalArgumentException("Maximum share-link TTL is unreasonable");
		}
		if (this.shareBaseUrl != null && this.shareBaseUrl.length() > 500) {
			throw new IllegalArgumentException("Share-link base URL is too long");
		}
	}
}
