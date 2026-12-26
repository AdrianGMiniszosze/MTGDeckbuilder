package com.deckbuilder.mtgdeckbuilder.infrastructure.security;

import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;

@Component
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class AuthEmailOutboxTokenCipher {

	private static final String KEY_DERIVATION_CONTEXT = "mtgdeckbuilder-auth-email-outbox-v1";
	private static final int NONCE_BYTES = 12;
	private static final int TAG_BITS = 128;
	private static final SecureRandom RANDOM = new SecureRandom();

	private final AuthEmailOutboxProperties properties;

	public AuthEmailOutboxTokenCipher(AuthEmailOutboxProperties properties) {
		this.properties = properties;
	}

	public byte[] encrypt(String rawToken) {
		try {
			final byte[] nonce = new byte[NONCE_BYTES];
			RANDOM.nextBytes(nonce);
			final Cipher cipher = createCipher();
			cipher.init(Cipher.ENCRYPT_MODE, this.encryptionKey(), new GCMParameterSpec(TAG_BITS, nonce));
			final byte[] encrypted = cipher.doFinal(rawToken.getBytes(StandardCharsets.UTF_8));
			return ByteBuffer.allocate(nonce.length + encrypted.length).put(nonce).put(encrypted).array();
		} catch (GeneralSecurityException exception) {
			throw new IllegalStateException("Unable to encrypt authentication email token");
		}
	}

	public String decrypt(byte[] ciphertext) {
		if (ciphertext == null || ciphertext.length <= NONCE_BYTES) {
			throw new IllegalStateException("Unable to decrypt authentication email token");
		}
		try {
			final ByteBuffer input = ByteBuffer.wrap(ciphertext);
			final byte[] nonce = new byte[NONCE_BYTES];
			input.get(nonce);
			final byte[] encrypted = new byte[input.remaining()];
			input.get(encrypted);
			final Cipher cipher = createCipher();
			cipher.init(Cipher.DECRYPT_MODE, this.encryptionKey(), new GCMParameterSpec(TAG_BITS, nonce));
			return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
		} catch (GeneralSecurityException exception) {
			throw new IllegalStateException("Unable to decrypt authentication email token");
		}
	}

	private SecretKeySpec encryptionKey() throws GeneralSecurityException {
		final byte[] secret = this.properties.getEncryptionKey() == null
				? new byte[0]
				: this.properties.getEncryptionKey().getBytes(StandardCharsets.UTF_8);
		if (secret.length < 32) {
			throw new IllegalStateException("Authentication email outbox encryption key must be at least 32 bytes");
		}
		final Mac hmac = Mac.getInstance("HmacSHA256");
		hmac.init(new SecretKeySpec(secret, "HmacSHA256"));
		return new SecretKeySpec(hmac.doFinal(KEY_DERIVATION_CONTEXT.getBytes(StandardCharsets.UTF_8)), "AES");
	}

	Cipher createCipher() throws GeneralSecurityException {
		return Cipher.getInstance("AES/GCM/NoPadding");
	}
}
