package com.deckbuilder.mtgdeckbuilder.application.tagging;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.net.URI;
import java.time.Duration;

/**
 * Selection and connection settings for the tagging model adapter. The
 * adapter stays disabled unless explicitly enabled, and an enabled
 * configuration must be complete so startup fails closed.
 */
@ConfigurationProperties(prefix = "tagging.model")
public class TaggingModelClientProperties {
	public static final String OPENAI_COMPATIBLE = "openai-compatible";
	public static final String STUB = "stub";

	private boolean enabled;
	private String provider = OPENAI_COMPATIBLE;
	private String baseUrl;
	private String path = "/v1/chat/completions";
	private String model;
	private String apiKey;
	private Duration timeout = Duration.ofSeconds(30);

	public boolean isEnabled() {
		return enabled;
	}

	public void setEnabled(boolean enabled) {
		this.enabled = enabled;
	}

	public String getProvider() {
		return provider;
	}

	public void setProvider(String provider) {
		this.provider = provider;
	}

	public String getBaseUrl() {
		return baseUrl;
	}

	public void setBaseUrl(String baseUrl) {
		this.baseUrl = baseUrl;
	}

	public String getPath() {
		return path;
	}

	public void setPath(String path) {
		this.path = path;
	}

	public String getModel() {
		return model;
	}

	public void setModel(String model) {
		this.model = model;
	}

	public String getApiKey() {
		return apiKey;
	}

	public void setApiKey(String apiKey) {
		this.apiKey = apiKey;
	}

	public Duration getTimeout() {
		return timeout;
	}

	public void setTimeout(Duration timeout) {
		this.timeout = timeout;
	}

	public void validate() {
		if (!this.enabled) {
			return;
		}
		if (!OPENAI_COMPATIBLE.equals(this.provider) && !STUB.equals(this.provider)) {
			throw new IllegalArgumentException("Invalid tagging model provider");
		}
		if (this.timeout == null || this.timeout.isZero() || this.timeout.isNegative()) {
			throw new IllegalArgumentException("Invalid tagging model timeout");
		}
		if (STUB.equals(this.provider)) {
			return;
		}
		requireText(this.model, "model");
		requireText(this.baseUrl, "base URL");
		validateBaseUrl(this.baseUrl);
		requireText(this.path, "path");
		validatePath(this.path);
		requireText(this.apiKey, "API key");
		if (hasForbiddenHeaderCharacters(this.apiKey)) {
			throw new IllegalArgumentException("Invalid tagging model API key");
		}
	}

	private static void requireText(String value, String field) {
		if (value == null || value.isBlank()) {
			throw new IllegalArgumentException("Invalid tagging model " + field);
		}
	}

	private static void validateBaseUrl(String value) {
		final URI uri;
		try {
			uri = URI.create(value);
		} catch (IllegalArgumentException exception) {
			throw new IllegalArgumentException("Invalid tagging model base URL");
		}
		if ((!"http".equalsIgnoreCase(uri.getScheme()) && !"https".equalsIgnoreCase(uri.getScheme()))
				|| uri.getHost() == null || uri.getRawUserInfo() != null || uri.getRawQuery() != null
				|| uri.getRawFragment() != null) {
			throw new IllegalArgumentException("Invalid tagging model base URL");
		}
	}

	private static void validatePath(String value) {
		if (!value.startsWith("/") || hasForbiddenHeaderCharacters(value) || value.indexOf('?') >= 0
				|| value.indexOf('#') >= 0) {
			throw new IllegalArgumentException("Invalid tagging model path");
		}
	}

	private static boolean hasForbiddenHeaderCharacters(String value) {
		return value.chars().anyMatch(character -> character <= 0x20 || character == 0x7f);
	}
}
