package com.deckbuilder.mtgdeckbuilder.infrastructure.config;

import com.deckbuilder.mtgdeckbuilder.infrastructure.security.AuthEmailProperties;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.AuthRateLimitProperties;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.CorsProperties;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.RefreshCookieProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.util.List;
import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Production Configuration Validator Tests")
@ExtendWith(OutputCaptureExtension.class)
class ProductionConfigurationValidatorTest {

	@Test
	@DisplayName("Should accept a complete secure production configuration")
	void shouldAcceptProductionConfiguration() {
		final Fixture fixture = fixture();
		final ProductionConfigurationValidator validator = validator(fixture);
		assertThatCode(validator::validate).doesNotThrowAnyException();
	}

	@Test
	@DisplayName("Should require PostgreSQL TLS")
	void shouldRequireDatabaseTls() {
		assertInvalid(environment -> environment.setProperty("spring.datasource.url",
				"jdbc:postgresql://db.example.com/mtg?sslmode=disable"));
		assertInvalid(environment -> environment.setProperty("spring.datasource.url",
				"jdbc:postgresql://db.example.com/mtg"));
		assertThatCode(() -> assertValid(environment -> environment.setProperty("spring.datasource.url",
				"jdbc:postgresql://db.example.com/mtg?sslmode=verify-full"))).doesNotThrowAnyException();
		assertThatCode(() -> assertValid(environment -> environment.setProperty("spring.datasource.url",
				"jdbc:postgresql://db-a.example.com,db-b.example.com/mtg?sslmode=require")))
				.doesNotThrowAnyException();
	}

	@Test
	@DisplayName("Should reject missing or loopback database URLs")
	void shouldRejectLocalDatabase() {
		assertInvalid(environment -> environment.setProperty("spring.datasource.url", ""));
		assertInvalid(environment -> environment.setProperty("spring.datasource.url", "jdbc:postgresql://localhost/db"));
		assertInvalid(environment -> environment.setProperty("spring.datasource.url", "jdbc:postgresql://127.0.0.1/db"));
		assertInvalid(environment -> environment.setProperty("spring.datasource.url", "jdbc:postgresql://127.0.0.2/db"));
		assertInvalid(environment -> environment.setProperty("spring.datasource.url", "jdbc:postgresql://2130706433/db"));
		assertInvalid(environment -> environment.setProperty("spring.datasource.url", "jdbc:postgresql://[::1]/db"));
		assertInvalid(environment -> environment.setProperty("spring.datasource.url", "jdbc:postgresql://db.example.com,localhost/db"));
		assertInvalid(environment -> environment.setProperty("spring.datasource.url", "postgresql://db.example.com/db"));
		assertInvalid(environment -> environment.setProperty("spring.datasource.url", "jdbc:mysql://db.example.com/db"));
		assertInvalid(environment -> environment.setProperty("spring.datasource.url", "jdbc:postgresql:/db"));
		assertInvalid(environment -> environment.setProperty("spring.datasource.url", "jdbc:postgresql://[broken/db"));
		assertInvalid(environment -> environment.setProperty("spring.datasource.url", "jdbc:postgresql://999.999.999.999/db"));
		assertInvalid(environment -> environment.setProperty("spring.datasource.url", "jdbc:postgresql://:5432/db"));
		assertInvalid(environment -> removeProperty(environment, "spring.datasource.url"));
		assertThatCode(() -> assertValid(environment -> environment.setProperty("spring.datasource.url",
				"jdbc:postgresql://db-a.example.com,db-b.example.com/db?sslmode=require")))
				.doesNotThrowAnyException();
		assertThatCode(() -> assertValid(environment -> environment.setProperty("spring.datasource.url",
				"jdbc:postgresql://user:pass@db.example.com/db?sslmode=verify-full")))
				.doesNotThrowAnyException();
	}

	@Test
	@DisplayName("Should require HTTPS for the public frontend")
	void shouldRequireHttpsFrontend() {
		assertInvalid((environment, email, limits, cors) -> email.setFrontendBaseUrl("http://app.example.com"));
		assertInvalid((environment, email, limits, cors) -> email.setFrontendBaseUrl(null));
	}

	@Test
	@DisplayName("Should require explicit HTTPS CORS origins")
	void shouldRequireSecureCorsOrigins() {
		assertInvalid((environment, email, limits, cors) -> cors.setAllowedOrigins(List.of()));
		assertInvalid((environment, email, limits, cors) -> cors.setAllowedOrigins(null));
		assertInvalid((environment, email, limits, cors) -> cors.setAllowedOrigins(List.of("http://app.example.com")));
		assertInvalid((environment, email, limits, cors) -> cors.setAllowedOrigins(Collections.singletonList(null)));
	}

	@Test
	@DisplayName("Should include the frontend link origin in CORS")
	void shouldMatchFrontendAndCorsOrigins() {
		assertInvalid((environment, email, limits, cors) ->
				cors.setAllowedOrigins(List.of("https://other.example.com")));
	}

	@Test
	@DisplayName("Should reject cross-site CORS origins when refresh cookies are SameSite=Strict")
	void shouldRequireSameSiteCorsOrigins() {
		assertInvalid((environment, email, limits, cors) ->
				cors.setAllowedOrigins(List.of("https://app.example.com", "https://other.example.net")));
		assertThatCode(() -> assertValid((environment, email, limits, cors) ->
				cors.setAllowedOrigins(List.of("https://app.example.com", "https://app.example.com:8443"))))
				.doesNotThrowAnyException();
	}

	@Test
	@DisplayName("Should require HTTPS for a configured share-link base URL")
	void shouldRequireHttpsShareLinkBaseUrl() {
		assertInvalid(environment -> environment.setProperty("app.private-links.share-base-url",
				"http://app.example.com/shared/decks"));
		assertInvalid(environment -> environment.setProperty("app.private-links.share-base-url", "https://["));
		assertInvalid(environment -> environment.setProperty("app.private-links.share-base-url", "https:///shared/decks"));
		assertInvalid(environment -> environment.setProperty("app.private-links.share-base-url",
				"https://user:pass@app.example.com/shared/decks"));
		assertThatCode(() -> assertValid(environment -> environment.setProperty("app.private-links.share-base-url", " ")))
				.doesNotThrowAnyException();
		assertThatCode(() -> assertValid(environment -> environment.setProperty("app.private-links.share-base-url",
				"https://app.example.com/shared/decks"))).doesNotThrowAnyException();
	}

	@Test
	@DisplayName("Should warn when production bootstrap-admin mode remains enabled")
	void shouldWarnWhenBootstrapAdminEnabled(CapturedOutput output) {
		final Fixture fixture = fixture();
		fixture.environment().setProperty("app.security.bootstrap-admin.enabled", "true");

		assertThatCode(validator(fixture)::validate).doesNotThrowAnyException();
		org.assertj.core.api.Assertions.assertThat(output).contains("BOOTSTRAP_ADMIN_ENABLED");
	}

	@Test
	@DisplayName("Should reject local mail sinks in production")
	void shouldRequireRemoteSmtp() {
		assertInvalid(environment -> removeProperty(environment, "spring.mail.host"));
		assertInvalid(environment -> environment.setProperty("spring.mail.host", "localhost"));
		assertInvalid(environment -> environment.setProperty("spring.mail.host", "127.0.0.1"));
		assertInvalid(environment -> environment.setProperty("spring.mail.host", "127.0.0.2"));
		assertInvalid(environment -> environment.setProperty("spring.mail.host", "2130706433"));
		assertInvalid(environment -> environment.setProperty("spring.mail.host", "smtp.localhost."));
		assertInvalid(environment -> environment.setProperty("spring.mail.host", "[::1"));
		assertInvalid(environment -> environment.setProperty("spring.mail.host", "mailpit"));
		assertInvalid(environment -> environment.setProperty("spring.mail.host", " "));
	}

	@Test
	@DisplayName("Should require encrypted SMTP")
	void shouldRequireSmtpEncryption() {
		assertInvalid(environment -> {
			environment.setProperty("spring.mail.properties.mail.smtp.starttls.enable", "false");
			environment.setProperty("spring.mail.properties.mail.smtp.ssl.enable", "false");
		});
		assertInvalid(environment -> environment.setProperty("spring.mail.properties.mail.smtp.ssl.enable", "true"));
		assertInvalid(environment -> {
			environment.setProperty("spring.mail.properties.mail.smtp.starttls.enable", "false");
			environment.setProperty("spring.mail.properties.mail.smtp.starttls.required", "true");
			environment.setProperty("spring.mail.properties.mail.smtp.ssl.enable", "false");
		});
		assertInvalid(environment -> environment.setProperty(
				"spring.mail.properties.mail.smtp.starttls.required", "false"));
		assertThatCode(() -> assertValid(environment -> {
			environment.setProperty("spring.mail.properties.mail.smtp.starttls.enable", "false");
			environment.setProperty("spring.mail.properties.mail.smtp.starttls.required", "false");
			environment.setProperty("spring.mail.properties.mail.smtp.ssl.enable", "true");
		})).doesNotThrowAnyException();
	}

	@Test
	@DisplayName("Should require positive SMTP connection, read and write timeouts")
	void shouldRequirePositiveSmtpTimeouts() {
		assertInvalid(environment -> environment.setProperty("spring.mail.properties.mail.smtp.connectiontimeout", "0"));
		assertInvalid(environment -> removeProperty(environment,
				"spring.mail.properties.mail.smtp.connectiontimeout"));
		assertInvalid(environment -> environment.setProperty("spring.mail.properties.mail.smtp.timeout", "-1"));
		assertInvalid(environment -> environment.setProperty("spring.mail.properties.mail.smtp.writetimeout", "0"));
		assertThatCode(() -> assertValid(environment -> {
			environment.setProperty("spring.mail.properties.mail.smtp.connectiontimeout", "1");
			environment.setProperty("spring.mail.properties.mail.smtp.timeout", "1");
			environment.setProperty("spring.mail.properties.mail.smtp.writetimeout", "1");
		})).doesNotThrowAnyException();
	}

	@Test
	@DisplayName("Should require credentials when SMTP auth is enabled")
	void shouldRequireSmtpCredentials() {
		assertInvalid(environment -> environment.setProperty("spring.mail.username", " "));
		assertInvalid(environment -> removeProperty(environment, "spring.mail.username"));
		assertInvalid(environment -> environment.setProperty("spring.mail.password", " "));
		assertInvalid(environment -> removeProperty(environment, "spring.mail.password"));
		assertThatCode(() -> assertValid(environment -> {
			environment.setProperty("spring.mail.properties.mail.smtp.auth", "false");
			environment.setProperty("spring.mail.username", "");
			environment.setProperty("spring.mail.password", "");
		})).doesNotThrowAnyException();
	}

	@Test
	@DisplayName("Should require enabled limits and a fresh Flyway install")
	void shouldRequireLimitsAndNoAutoBaseline() {
		assertInvalid((environment, email, limits, cors) -> limits.setEnabled(false));
		assertInvalid(environment -> environment.setProperty("spring.flyway.baseline-on-migrate", "true"));
	}

	@Test
	@DisplayName("Should require the production refresh cookie policy")
	void shouldRequireHardenedRefreshCookie() {
		assertInvalidCookie(cookie -> cookie.setSecure(false));
		assertInvalidCookie(cookie -> cookie.setSameSite("None"));
		assertInvalidCookie(cookie -> cookie.setSameSite("Lax"));
		assertInvalidCookie(cookie -> cookie.setSameSite(null));
		assertInvalidCookie(cookie -> cookie.setSameSite(" "));
		assertInvalidCookie(cookie -> cookie.setPath("/"));
	}

	private static void assertInvalid(EnvironmentChange change) {
		final Fixture fixture = fixture();
		change.apply(fixture.environment());
		assertThatThrownBy(validator(fixture)::validate).isInstanceOf(IllegalStateException.class);
	}

	private static void assertValid(EnvironmentChange change) {
		final Fixture fixture = fixture();
		change.apply(fixture.environment());
		validator(fixture).validate();
	}

	private static void assertValid(BeanChange change) {
		final Fixture fixture = fixture();
		change.apply(fixture.environment(), fixture.email(), fixture.limits(), fixture.cors());
		validator(fixture).validate();
	}

	private static void assertInvalid(BeanChange change) {
		final Fixture fixture = fixture();
		change.apply(fixture.environment(), fixture.email(), fixture.limits(), fixture.cors());
		assertThatThrownBy(validator(fixture)::validate).isInstanceOf(IllegalStateException.class);
	}

	private static void assertInvalidCookie(java.util.function.Consumer<RefreshCookieProperties> change) {
		final Fixture fixture = fixture();
		change.accept(fixture.cookie());
		assertThatThrownBy(validator(fixture)::validate).isInstanceOf(IllegalStateException.class);
	}

	private static ProductionConfigurationValidator validator(Fixture fixture) {
		return new ProductionConfigurationValidator(fixture.environment(), fixture.email(),
				fixture.limits(), fixture.cors(), fixture.cookie());
	}

	private static Fixture fixture() {
		final MockEnvironment environment = new MockEnvironment()
				.withProperty("spring.datasource.url", "jdbc:postgresql://db.example.com/mtg?sslmode=require")
				.withProperty("spring.mail.host", "smtp.example.com")
				.withProperty("spring.mail.properties.mail.smtp.auth", "true")
				.withProperty("spring.mail.properties.mail.smtp.connectiontimeout", "5000")
				.withProperty("spring.mail.properties.mail.smtp.timeout", "5000")
				.withProperty("spring.mail.properties.mail.smtp.writetimeout", "5000")
				.withProperty("spring.mail.properties.mail.smtp.starttls.enable", "true")
				.withProperty("spring.mail.properties.mail.smtp.starttls.required", "true")
				.withProperty("spring.mail.properties.mail.smtp.ssl.enable", "false")
				.withProperty("app.security.bootstrap-admin.enabled", "false")
				.withProperty("spring.mail.username", "smtp-user")
				.withProperty("spring.mail.password", "smtp-password")
				.withProperty("spring.flyway.baseline-on-migrate", "false");
		final AuthEmailProperties email = new AuthEmailProperties();
		email.setFrontendBaseUrl("https://app.example.com");
		final AuthRateLimitProperties limits = new AuthRateLimitProperties();
		final CorsProperties cors = new CorsProperties();
		cors.setAllowedOrigins(List.of("https://app.example.com"));
		final RefreshCookieProperties cookie = new RefreshCookieProperties();
		return new Fixture(environment, email, limits, cors, cookie);
	}

	@SuppressWarnings("unchecked")
	private static void removeProperty(MockEnvironment environment, String name) {
		((MapPropertySource) environment.getPropertySources().get("mockProperties")).getSource().remove(name);
	}

	private record Fixture(MockEnvironment environment, AuthEmailProperties email,
			AuthRateLimitProperties limits, CorsProperties cors, RefreshCookieProperties cookie) {
	}

	@FunctionalInterface
	private interface EnvironmentChange {
		void apply(MockEnvironment environment);
	}

	@FunctionalInterface
	private interface BeanChange {
		void apply(MockEnvironment environment, AuthEmailProperties email,
				AuthRateLimitProperties limits, CorsProperties cors);
	}
}
