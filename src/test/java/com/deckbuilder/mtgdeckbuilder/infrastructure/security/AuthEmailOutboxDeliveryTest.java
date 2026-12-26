package com.deckbuilder.mtgdeckbuilder.infrastructure.security;

import com.deckbuilder.mtgdeckbuilder.model.AccountActionPurpose;
import com.deckbuilder.mtgdeckbuilder.model.AuthEmailMessageType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Authentication Email Outbox Delivery Tests")
class AuthEmailOutboxDeliveryTest {

	@Test
	@DisplayName("Should redact recipient and encrypted payload from diagnostic text")
	void shouldRedactPrivateFieldsFromToString() {
		final AuthEmailOutboxDelivery delivery = new AuthEmailOutboxDelivery(3L,
				AuthEmailMessageType.PASSWORD_RESET, AccountActionPurpose.PASSWORD_RESET,
				"private@example.test", "secret-bytes".getBytes(java.nio.charset.StandardCharsets.UTF_8), 2);

		assertThat(delivery.toString()).contains("PASSWORD_RESET", "attemptCount=2")
				.doesNotContain("private@example.test", "secret-bytes");
	}
}
