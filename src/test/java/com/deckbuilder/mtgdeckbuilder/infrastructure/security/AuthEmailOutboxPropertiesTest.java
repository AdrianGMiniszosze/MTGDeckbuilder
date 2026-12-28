package com.deckbuilder.mtgdeckbuilder.infrastructure.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Authentication Email Outbox Properties Tests")
class AuthEmailOutboxPropertiesTest {

	@Test
	@DisplayName("Should require a strong encryption key and valid retry bounds")
	void shouldValidateSecretAndRetryBounds() {
		final AuthEmailOutboxProperties properties = new AuthEmailOutboxProperties();
		assertThatThrownBy(properties::validate).isInstanceOf(IllegalStateException.class);

		properties.setEncryptionKey("short-key");
		assertThatThrownBy(properties::validate).isInstanceOf(IllegalStateException.class);

		properties.setEncryptionKey("test-only-email-outbox-encryption-key-0123456789");
		assertThatCode(properties::validate).doesNotThrowAnyException();

		properties.setBatchSize(501);
		assertThatThrownBy(properties::validate).isInstanceOf(IllegalStateException.class);
	}

	@Test
	@DisplayName("Should reject invalid polling, lease, retry and batch values")
	void shouldRejectInvalidBounds() {
		assertInvalid(properties -> properties.setPollDelay(null));
		assertInvalid(properties -> properties.setLeaseDuration(Duration.ZERO));
		assertInvalid(properties -> properties.setInitialRetryDelay(Duration.ofSeconds(-1)));
		assertInvalid(properties -> properties.setMaximumRetryDelay(Duration.ZERO));
		assertInvalid(properties -> properties.setMaximumRetryDelay(Duration.ofSeconds(1)));
		assertInvalid(properties -> properties.setDeadRetention(null));
		assertInvalid(properties -> properties.setDeadRetention(Duration.ZERO));
		assertInvalid(properties -> properties.setPurgeDelay(Duration.ofSeconds(-1)));
		assertInvalid(properties -> properties.setBatchSize(0));
		assertInvalid(properties -> properties.setMaxAttempts(0));
	}

	private static void assertInvalid(java.util.function.Consumer<AuthEmailOutboxProperties> change) {
		final AuthEmailOutboxProperties properties = validProperties();
		change.accept(properties);
		assertThatThrownBy(properties::validate).isInstanceOf(IllegalStateException.class);
	}

	private static AuthEmailOutboxProperties validProperties() {
		final AuthEmailOutboxProperties properties = new AuthEmailOutboxProperties();
		properties.setEncryptionKey("test-only-email-outbox-encryption-key-0123456789");
		return properties;
	}
}
