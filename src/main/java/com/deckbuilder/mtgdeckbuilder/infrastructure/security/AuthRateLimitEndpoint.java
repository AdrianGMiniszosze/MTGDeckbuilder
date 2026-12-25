package com.deckbuilder.mtgdeckbuilder.infrastructure.security;

import java.util.Arrays;
import java.util.Optional;

/**
 * The explicit set of application routes that consume a peer-address
 * rate-limit bucket.
 */
public enum AuthRateLimitEndpoint {
	LOGIN("POST", "/auth/login", "login"),
	REGISTER("POST", "/auth/register", "register"),
	REFRESH("POST", "/auth/refresh", "refresh"),
	EMAIL_VERIFY("POST", "/auth/verify-email", "email_verify"),
	EMAIL_RESEND("POST", "/auth/verify-email/resend", "email_resend"),
	PASSWORD_RESET_REQUEST("POST", "/auth/password-reset/request", "password_reset_request"),
	PASSWORD_RESET("POST", "/auth/password-reset", "password_reset"),
	PASSWORD_CHANGE("POST", "/auth/password", "password_change"),
	EMAIL_CHANGE("POST", "/auth/email", "email_change"),
	EMAIL_CHANGE_CONFIRM("POST", "/auth/email/confirm", "email_change_confirm"),
	SHARE_LINK_CREATE("POST", "/decks/{id}/share-links", "share_link_create"),
	SHARE_LINK_LIST("GET", "/decks/{id}/share-links", "share_link_list"),
	SHARE_LINK_REVOKE("DELETE", "/decks/{id}/share-links/{link_id}", "share_link_revoke"),
	SHARED_DECK_READ("GET", "/shared/decks/{token}", "shared_deck_read"),
	SHARED_DECK_COPY("POST", "/shared/decks/{token}/copy", "shared_deck_copy"),
	DECK_IMPORT_URL("POST", "/decks/{id}/import-url", "deck_import_url"),
	CARD_LIST("GET", "/cards", "card_list"),
	CARD_SEARCH("GET", "/cards/search", "card_search"),
	DECK_LIST("GET", "/decks", "deck_list"),
	DECK_SUMMARIES("GET", "/decks/summaries", "deck_summaries"),
	DECK_VALIDATION("GET", "/decks/{id}/validation", "deck_validation"),
	DECK_IMPORT("POST", "/decks/{id}/import", "deck_import"),
	COLLECTION_READ("GET", "/collection", "collection_read"),
	COLLECTION_ADD("POST", "/collection", "collection_add"),
	COLLECTION_UPDATE("PUT", "/collection/{id}", "collection_update"),
	COLLECTION_DELETE("DELETE", "/collection/{id}", "collection_delete");

	private final String method;
	private final String path;
	private final String metricName;

	AuthRateLimitEndpoint(String method, String path, String metricName) {
		this.method = method;
		this.path = path;
		this.metricName = metricName;
	}

	public String metricName() {
		return this.metricName;
	}

	public static Optional<AuthRateLimitEndpoint> resolve(String method, String path) {
		if (method == null || path == null) {
			return Optional.empty();
		}
		return Arrays.stream(values())
				.filter(endpoint -> endpoint.method.equalsIgnoreCase(method) && endpoint.matches(path))
				.findFirst();
	}

	private boolean matches(String requestPath) {
		if (this.path.equals(requestPath)) {
			return true;
		}
		final String[] pattern = this.path.split("/");
		final String[] actual = requestPath.split("/");
		if (pattern.length != actual.length) {
			return false;
		}
		for (int index = 0; index < pattern.length; index++) {
			if (pattern[index].startsWith("{")) {
				if (actual[index].isBlank()) {
					return false;
				}
			} else if (!pattern[index].equals(actual[index])) {
				return false;
			}
		}
		return true;
	}
}
