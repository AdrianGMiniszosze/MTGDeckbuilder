package com.deckbuilder.mtgdeckbuilder.infrastructure.security;

import jakarta.annotation.PostConstruct;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
@ConfigurationProperties(prefix = "app.security.email.outbox")
@Getter
@Setter
public class AuthEmailOutboxProperties {

	private Duration pollDelay = Duration.ofSeconds(5);
	// Keep above the worst single SMTP attempt (connect + read + write timeouts).
	// The worker renews remaining claimed rows before each delivery.
	private Duration leaseDuration = Duration.ofMinutes(2);
	private Duration initialRetryDelay = Duration.ofSeconds(30);
	// Per-retry cap. With the default 8 attempts the largest interval is ~32m
	// and the whole retry window is ~64m; raise maxAttempts to reach the cap.
	private Duration maximumRetryDelay = Duration.ofHours(6);
	private Duration deadRetention = Duration.ofDays(7);
	private Duration purgeDelay = Duration.ofHours(1);
	private String encryptionKey;
	private int batchSize = 50;
	private int maxAttempts = 8;

	@PostConstruct
	void validate() {
		if (!positive(this.pollDelay) || !positive(this.leaseDuration) || !positive(this.initialRetryDelay)
				|| !positive(this.maximumRetryDelay) || this.maximumRetryDelay.compareTo(this.initialRetryDelay) < 0
				|| !positive(this.deadRetention) || !positive(this.purgeDelay)
				|| this.batchSize < 1 || this.batchSize > 500 || this.maxAttempts < 1
				|| this.encryptionKey == null || this.encryptionKey.getBytes(java.nio.charset.StandardCharsets.UTF_8).length < 32) {
			throw new IllegalStateException("Authentication email outbox settings are invalid");
		}
	}

	private static boolean positive(Duration duration) {
		return duration != null && !duration.isNegative() && !duration.isZero();
	}
}
