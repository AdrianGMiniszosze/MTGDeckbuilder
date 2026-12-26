package com.deckbuilder.mtgdeckbuilder.infrastructure.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.crypto.Cipher;
import java.security.GeneralSecurityException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Auth Email Outbox Token Cipher Tests")
class AuthEmailOutboxTokenCipherTest {

	@Test
	@DisplayName("Should encrypt tokens with fresh nonces and reject tampered ciphertext")
	void shouldEncryptAndAuthenticateTokens() {
		final AuthEmailOutboxProperties properties = new AuthEmailOutboxProperties();
		properties.setEncryptionKey("test-only-email-outbox-encryption-key-0123456789");
		final AuthEmailOutboxTokenCipher cipher = new AuthEmailOutboxTokenCipher(properties);

		final byte[] first = cipher.encrypt("one-time-action-token");
		final byte[] second = cipher.encrypt("one-time-action-token");

		assertThat(first).isNotEqualTo(second);
		assertThat(new String(first, java.nio.charset.StandardCharsets.UTF_8))
				.doesNotContain("one-time-action-token");
		assertThat(cipher.decrypt(first)).isEqualTo("one-time-action-token");

		first[first.length - 1] ^= 0x01;
		assertThatThrownBy(() -> cipher.decrypt(first)).isInstanceOf(IllegalStateException.class);
		assertThatThrownBy(() -> cipher.decrypt(null)).isInstanceOf(IllegalStateException.class);
		assertThatThrownBy(() -> cipher.decrypt(new byte[12])).isInstanceOf(IllegalStateException.class);
		assertThatThrownBy(() -> failingCipher(properties).encrypt("token"))
				.hasMessage("Unable to encrypt authentication email token");
		assertThatThrownBy(() -> failingCipher(properties).decrypt(second))
				.hasMessage("Unable to decrypt authentication email token");

		properties.setEncryptionKey(null);
		assertThatThrownBy(() -> new AuthEmailOutboxTokenCipher(properties).encrypt("token"))
				.hasMessageContaining("at least 32 bytes");
		properties.setEncryptionKey("short");
		assertThatThrownBy(() -> new AuthEmailOutboxTokenCipher(properties).encrypt("token"))
				.hasMessageContaining("at least 32 bytes");
	}

	private static AuthEmailOutboxTokenCipher failingCipher(AuthEmailOutboxProperties properties) {
		return new AuthEmailOutboxTokenCipher(properties) {
			@Override
			Cipher createCipher() throws GeneralSecurityException {
				throw new GeneralSecurityException("provider unavailable");
			}
		};
	}
}
