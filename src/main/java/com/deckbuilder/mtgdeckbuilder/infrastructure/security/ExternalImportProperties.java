package com.deckbuilder.mtgdeckbuilder.infrastructure.security;

import jakarta.annotation.PostConstruct;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Security bounds for server-side external deck URL imports.
 */
@Component
@ConfigurationProperties(prefix = "app.private-links.import")
@Data
public class ExternalImportProperties {

	private List<String> allowedHosts = new ArrayList<>(List.of("archidekt.com", "www.archidekt.com"));
	private int maxRedirects = 3;
	private Duration connectTimeout = Duration.ofSeconds(3);
	private Duration readTimeout = Duration.ofSeconds(5);
	private int maxResponseBytes = 1_000_000;

	@PostConstruct
	void validate() {
		if (this.allowedHosts == null || this.allowedHosts.isEmpty()) {
			throw new IllegalArgumentException("External import requires at least one allowed host");
		}
		final List<String> normalized = new ArrayList<>();
		for (final String host : this.allowedHosts) {
			if (host == null || host.isBlank() || host.contains("/") || host.contains(":")) {
				throw new IllegalArgumentException("External import allowed hosts must be plain host names");
			}
			normalized.add(host.trim().toLowerCase(Locale.ROOT));
		}
		this.allowedHosts = List.copyOf(normalized);
		if (this.maxRedirects < 0 || this.maxRedirects > 10) {
			throw new IllegalArgumentException("External import max redirects must be between 0 and 10");
		}
		if (this.connectTimeout == null || this.connectTimeout.isNegative() || this.connectTimeout.isZero()) {
			throw new IllegalArgumentException("External import connect timeout must be positive");
		}
		if (this.readTimeout == null || this.readTimeout.isNegative() || this.readTimeout.isZero()) {
			throw new IllegalArgumentException("External import read timeout must be positive");
		}
		if (this.maxResponseBytes < 1_024 || this.maxResponseBytes > 10_000_000) {
			throw new IllegalArgumentException("External import max response bytes must be between 1024 and 10000000");
		}
	}

	public boolean isAllowedHost(String host) {
		return host != null && this.allowedHosts.contains(host.toLowerCase(Locale.ROOT));
	}
}
