package com.deckbuilder.mtgdeckbuilder.infrastructure.config;

import com.deckbuilder.mtgdeckbuilder.infrastructure.security.AuthEmailProperties;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.AuthRateLimitProperties;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.CorsProperties;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.RefreshCookieProperties;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Locale;
import java.util.Set;

/**
 * Fail-fast checks for configuration mistakes that would make production
 * authentication or email links unsafe or unusable.
 */
@Component
@Profile("prod")
@RequiredArgsConstructor
public class ProductionConfigurationValidator {

	private static final Set<String> LOCAL_SMTP_HOSTS = Set.of("localhost", "mailpit");

	private final Environment environment;
	private final AuthEmailProperties emailProperties;
	private final AuthRateLimitProperties rateLimitProperties;
	private final CorsProperties corsProperties;
	private final RefreshCookieProperties refreshCookieProperties;

	@PostConstruct
	void validate() {
		requireRemoteDatabase(this.environment.getProperty("spring.datasource.url"));
		requireHttpsFrontend(this.emailProperties.getFrontendBaseUrl());
		requireHttpsCorsOrigins(this.corsProperties.getAllowedOrigins());
		requireFrontendOriginAllowed();
		requireHardenedRefreshCookie();
		requireRemoteSmtp(this.environment.getProperty("spring.mail.host"));
		requireSecureSmtpTransport();
		requirePositiveSmtpTimeouts();
		requireCredentialsWhenSmtpAuthEnabled();
		requireSharedRateLimits();
		requireFreshFlywayInstallation();
	}

	private static void requireRemoteDatabase(String url) {
		if (url == null || url.isBlank() || isLoopback(url)) {
			throw new IllegalStateException("Production requires a configured remote PostgreSQL URL");
		}
	}

	private static void requireHttpsFrontend(String frontendUrl) {
		if (frontendUrl == null || !frontendUrl.startsWith("https://")) {
			throw new IllegalStateException("Production APP_PUBLIC_URL must use HTTPS");
		}
	}

	private static void requireHttpsCorsOrigins(Iterable<String> origins) {
		if (origins == null || !origins.iterator().hasNext()) {
			throw new IllegalStateException("Production requires at least one explicit CORS origin");
		}
		for (String origin : origins) {
			if (origin == null || !origin.startsWith("https://")) {
				throw new IllegalStateException("Production CORS origins must be explicit HTTPS origins");
			}
		}
	}

	private void requireFrontendOriginAllowed() {
		final URI frontend = URI.create(this.emailProperties.getFrontendBaseUrl());
		final String frontendOrigin = frontend.getScheme() + "://" + frontend.getRawAuthority();
		if (!this.corsProperties.getAllowedOrigins().contains(frontendOrigin)) {
			throw new IllegalStateException("APP_PUBLIC_URL origin must be included in CORS_ALLOWED_ORIGINS");
		}
	}

	private void requireHardenedRefreshCookie() {
		if (!this.refreshCookieProperties.isSecure()) {
			throw new IllegalStateException("Production refresh cookie must set Secure");
		}
		if (!"Strict".equalsIgnoreCase(this.refreshCookieProperties.getSameSite())) {
			throw new IllegalStateException("Production refresh cookie must use SameSite=Strict");
		}
		if (!"/auth".equals(this.refreshCookieProperties.getPath())) {
			throw new IllegalStateException("Production refresh cookie path must be /auth");
		}
	}

	private static void requireRemoteSmtp(String host) {
		if (host == null || host.isBlank() || isLoopbackHost(host)) {
			throw new IllegalStateException("Production MAIL_HOST must be a remote SMTP provider");
		}
	}

	private void requireSecureSmtpTransport() {
		final boolean startTls = this.environment.getProperty(
				"spring.mail.properties.mail.smtp.starttls.enable", Boolean.class, false);
		final boolean ssl = this.environment.getProperty(
				"spring.mail.properties.mail.smtp.ssl.enable", Boolean.class, false);
		if (!startTls && !ssl) {
			throw new IllegalStateException("Production SMTP must use STARTTLS or implicit TLS");
		}
	}

	private void requirePositiveSmtpTimeouts() {
		for (final String property : Set.of(
				"spring.mail.properties.mail.smtp.connectiontimeout",
				"spring.mail.properties.mail.smtp.timeout",
				"spring.mail.properties.mail.smtp.writetimeout")) {
			final Integer timeout = this.environment.getProperty(property, Integer.class);
			if (timeout == null || timeout <= 0) {
				throw new IllegalStateException("Production SMTP connection, read and write timeouts must be positive");
			}
		}
	}

	private void requireCredentialsWhenSmtpAuthEnabled() {
		final boolean authentication = this.environment.getProperty(
				"spring.mail.properties.mail.smtp.auth", Boolean.class, false);
		if (authentication) {
			final String username = this.environment.getProperty("spring.mail.username");
			final String password = this.environment.getProperty("spring.mail.password");
			if (username == null || username.isBlank() || password == null || password.isBlank()) {
				throw new IllegalStateException("Production SMTP authentication requires credentials");
			}
		}
	}

	private void requireSharedRateLimits() {
		if (!this.rateLimitProperties.isEnabled()) {
			throw new IllegalStateException("Production authentication rate limits must be enabled");
		}
	}

	private void requireFreshFlywayInstallation() {
		if (this.environment.getProperty("spring.flyway.baseline-on-migrate", Boolean.class, false)) {
			throw new IllegalStateException("Production Flyway baseline-on-migrate must be disabled");
		}
	}

	private static boolean isLoopback(String value) {
		if (!value.regionMatches(true, 0, "jdbc:", 0, 5)) {
			return true;
		}
		try {
			final URI url = URI.create(value.substring("jdbc:".length()));
			if (!"postgresql".equalsIgnoreCase(url.getScheme()) || url.getRawAuthority() == null) {
				return true;
			}
			String authority = url.getRawAuthority();
			final int userInfoEnd = authority.lastIndexOf('@');
			if (userInfoEnd >= 0) {
				authority = authority.substring(userInfoEnd + 1);
			}
			for (String hostAndPort : authority.split(",")) {
				final String host = URI.create("postgresql://" + hostAndPort).getHost();
				if (host == null || isLoopbackHost(host)) {
					return true;
				}
			}
			return false;
		} catch (IllegalArgumentException exception) {
			return true;
		}
	}

	private static boolean isLoopbackHost(String value) {
		final String host = normalizeHost(value);
		if (LOCAL_SMTP_HOSTS.contains(host) || host.endsWith(".localhost")) {
			return true;
		}
		if (!host.matches("[0-9.]+") && !host.contains(":")) {
			return false;
		}
		try {
			return InetAddress.getByName(host).isLoopbackAddress();
		} catch (UnknownHostException exception) {
			return true;
		}
	}

	private static String normalizeHost(String value) {
		String host = value.trim().toLowerCase(Locale.ROOT);
		if (host.startsWith("[") && host.endsWith("]")) {
			host = host.substring(1, host.length() - 1);
		}
		while (host.endsWith(".")) {
			host = host.substring(0, host.length() - 1);
		}
		return host;
	}
}
