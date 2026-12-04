package com.deckbuilder.mtgdeckbuilder.infrastructure.security;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Attributes of the HttpOnly refresh-token cookie. The cookie name itself is
 * part of the API contract and intentionally not configurable.
 */
@Component
@ConfigurationProperties(prefix = "app.security.refresh-cookie")
@Data
public class RefreshCookieProperties {

	/** Path scope; the cookie is only sent to the auth endpoints. */
	private String path = "/auth";

	/** SameSite attribute: Strict, Lax or None. */
	private String sameSite = "Strict";

	/** Require HTTPS for the cookie. Must be true in production. */
	private boolean secure = true;
}
