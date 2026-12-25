package com.deckbuilder.mtgdeckbuilder.infrastructure.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Auth Rate Limit Endpoint Tests")
class AuthRateLimitEndpointTest {

	@Test
	@DisplayName("Should resolve each public auth endpoint")
	void shouldResolveKnownRoutes() {
		assertThat(AuthRateLimitEndpoint.resolve("POST", "/auth/login"))
				.contains(AuthRateLimitEndpoint.LOGIN);
		assertThat(AuthRateLimitEndpoint.resolve("POST", "/auth/register"))
				.contains(AuthRateLimitEndpoint.REGISTER);
		assertThat(AuthRateLimitEndpoint.resolve("POST", "/auth/refresh"))
				.contains(AuthRateLimitEndpoint.REFRESH);
		assertThat(AuthRateLimitEndpoint.resolve("POST", "/auth/logout")).isEmpty();
		assertThat(AuthRateLimitEndpoint.resolve("POST", "/auth/verify-email"))
				.contains(AuthRateLimitEndpoint.EMAIL_VERIFY);
		assertThat(AuthRateLimitEndpoint.resolve("POST", "/auth/verify-email/resend"))
				.contains(AuthRateLimitEndpoint.EMAIL_RESEND);
		assertThat(AuthRateLimitEndpoint.resolve("POST", "/auth/password-reset/request"))
				.contains(AuthRateLimitEndpoint.PASSWORD_RESET_REQUEST);
		assertThat(AuthRateLimitEndpoint.resolve("POST", "/auth/password-reset"))
				.contains(AuthRateLimitEndpoint.PASSWORD_RESET);
		assertThat(AuthRateLimitEndpoint.resolve("POST", "/auth/password"))
				.contains(AuthRateLimitEndpoint.PASSWORD_CHANGE);
		assertThat(AuthRateLimitEndpoint.resolve("POST", "/auth/email"))
				.contains(AuthRateLimitEndpoint.EMAIL_CHANGE);
		assertThat(AuthRateLimitEndpoint.resolve("POST", "/auth/email/confirm"))
				.contains(AuthRateLimitEndpoint.EMAIL_CHANGE_CONFIRM);
		assertThat(AuthRateLimitEndpoint.resolve("POST", "/decks/42/share-links"))
				.contains(AuthRateLimitEndpoint.SHARE_LINK_CREATE);
		assertThat(AuthRateLimitEndpoint.resolve("GET", "/decks/42/share-links"))
				.contains(AuthRateLimitEndpoint.SHARE_LINK_LIST);
		assertThat(AuthRateLimitEndpoint.resolve("DELETE", "/decks/42/share-links/9"))
				.contains(AuthRateLimitEndpoint.SHARE_LINK_REVOKE);
		assertThat(AuthRateLimitEndpoint.resolve("GET", "/shared/decks/abc_DEF-123"))
				.contains(AuthRateLimitEndpoint.SHARED_DECK_READ);
		assertThat(AuthRateLimitEndpoint.resolve("POST", "/shared/decks/abc_DEF-123/copy"))
				.contains(AuthRateLimitEndpoint.SHARED_DECK_COPY);
		assertThat(AuthRateLimitEndpoint.resolve("POST", "/decks/42/import-url"))
				.contains(AuthRateLimitEndpoint.DECK_IMPORT_URL);
		assertThat(AuthRateLimitEndpoint.resolve("GET", "/cards"))
				.contains(AuthRateLimitEndpoint.CARD_LIST);
		assertThat(AuthRateLimitEndpoint.resolve("GET", "/cards/search"))
				.contains(AuthRateLimitEndpoint.CARD_SEARCH);
		assertThat(AuthRateLimitEndpoint.resolve("GET", "/decks"))
				.contains(AuthRateLimitEndpoint.DECK_LIST);
		assertThat(AuthRateLimitEndpoint.resolve("GET", "/decks/summaries"))
				.contains(AuthRateLimitEndpoint.DECK_SUMMARIES);
		assertThat(AuthRateLimitEndpoint.resolve("GET", "/decks/42/validation"))
				.contains(AuthRateLimitEndpoint.DECK_VALIDATION);
		assertThat(AuthRateLimitEndpoint.resolve("POST", "/decks/42/import"))
				.contains(AuthRateLimitEndpoint.DECK_IMPORT);
		assertThat(AuthRateLimitEndpoint.resolve("GET", "/collection"))
				.contains(AuthRateLimitEndpoint.COLLECTION_READ);
		assertThat(AuthRateLimitEndpoint.resolve("POST", "/collection"))
				.contains(AuthRateLimitEndpoint.COLLECTION_ADD);
		assertThat(AuthRateLimitEndpoint.resolve("PUT", "/collection/9"))
				.contains(AuthRateLimitEndpoint.COLLECTION_UPDATE);
		assertThat(AuthRateLimitEndpoint.resolve("DELETE", "/collection/9"))
				.contains(AuthRateLimitEndpoint.COLLECTION_DELETE);
		assertThat(AuthRateLimitEndpoint.LOGIN.metricName()).isEqualTo("login");
		assertThat(AuthRateLimitEndpoint.SHARED_DECK_READ.metricName()).isEqualTo("shared_deck_read");
	}

	@Test
	@DisplayName("Should ignore other methods and paths")
	void shouldIgnoreUnknownRoutes() {
		assertThat(AuthRateLimitEndpoint.resolve("GET", "/auth/login")).isEmpty();
		assertThat(AuthRateLimitEndpoint.resolve("POST", "/auth/me")).isEmpty();
		assertThat(AuthRateLimitEndpoint.resolve("POST", "/auth/password-reset/unknown")).isEmpty();
		assertThat(AuthRateLimitEndpoint.resolve("GET", "/decks/42/share-links/9")).isEmpty();
		assertThat(AuthRateLimitEndpoint.resolve("GET", "/shared/decks/")).isEmpty();
		assertThat(AuthRateLimitEndpoint.resolve("POST", "/decks//share-links")).isEmpty();
		assertThat(AuthRateLimitEndpoint.resolve("POST", "/decks/42/import-url/extra")).isEmpty();
		assertThat(AuthRateLimitEndpoint.resolve(null, "/auth/login")).isEmpty();
		assertThat(AuthRateLimitEndpoint.resolve("POST", null)).isEmpty();
	}
}
