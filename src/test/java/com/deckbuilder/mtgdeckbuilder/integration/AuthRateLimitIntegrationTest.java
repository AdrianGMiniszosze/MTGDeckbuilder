package com.deckbuilder.mtgdeckbuilder.integration;

import com.deckbuilder.mtgdeckbuilder.application.implement.AccountLifecycleService;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@DisplayName("Authentication Rate Limit Integration Tests")
@AutoConfigureMockMvc
@TestPropertySource(properties = {
		"app.security.rate-limit.enabled=true",
		"app.security.rate-limit.login-limit=2",
		"app.security.rate-limit.login-window=PT1H",
		"app.security.rate-limit.login-identity-limit=2",
		"app.security.rate-limit.login-identity-window=PT1H",
		"app.security.rate-limit.register-limit=1",
		"app.security.rate-limit.register-window=PT1H",
		"app.security.rate-limit.refresh-limit=2",
		"app.security.rate-limit.refresh-window=PT1H",
		"app.security.rate-limit.email-verify-limit=1",
		"app.security.rate-limit.email-verify-window=PT1H",
		"app.security.rate-limit.email-resend-limit=1",
		"app.security.rate-limit.email-resend-window=PT1H",
		"app.security.rate-limit.email-resend-identity-limit=1",
		"app.security.rate-limit.email-resend-identity-window=PT1H",
		"app.security.rate-limit.card-search-limit=2",
		"app.security.rate-limit.card-search-window=PT1H",
		"app.security.rate-limit.password-reset-request-limit=1",
		"app.security.rate-limit.password-reset-request-window=PT1H",
		"app.security.rate-limit.password-reset-request-identity-limit=1",
		"app.security.rate-limit.password-reset-request-identity-window=PT1H",
		"app.security.rate-limit.password-reset-limit=1",
		"app.security.rate-limit.password-reset-window=PT1H"
})
class AuthRateLimitIntegrationTest extends PostgresIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private MeterRegistry meterRegistry;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@MockitoBean
	private AccountLifecycleService accountLifecycleService;

	@BeforeEach
	void clearRateLimitBuckets() {
		// The limiter is shared through PostgreSQL and survives reruns; a fixed
		// window inherited from a previous run would make the first request 429.
		this.jdbcTemplate.update("DELETE FROM auth_rate_limit_buckets");
	}

	@Test
	@DisplayName("Should throttle login with 429 and Retry-After without exposing identity")
	void shouldThrottleLogin() throws Exception {
		final String address = "198.51.100.71";
		login(address).andExpect(status().isUnauthorized());
		login(address).andExpect(status().isUnauthorized());
		login(address).andExpect(status().isTooManyRequests())
				.andExpect(header().exists("Retry-After"))
				.andExpect(jsonPath("$.error").value("RATE_LIMIT_EXCEEDED"))
				.andExpect(jsonPath("$.message").value("Too many authentication requests. Retry later."));

		assertThat(this.meterRegistry.get("auth.rate_limit.rejected").tag("endpoint", "login").counter().count())
				.isGreaterThanOrEqualTo(1);
	}

	@Test
	@DisplayName("Should keep buckets separate by peer address")
	void shouldSeparatePeerAddresses() throws Exception {
		final String exhausted = "198.51.100.72";
		login(exhausted, "peer-one@example.com").andExpect(status().isUnauthorized());
		login(exhausted, "peer-one@example.com").andExpect(status().isUnauthorized());
		login(exhausted, "peer-one@example.com").andExpect(status().isTooManyRequests());

		login("198.51.100.73", "peer-two@example.com").andExpect(status().isUnauthorized());
	}

	@Test
	@DisplayName("Should isolate route buckets")
	void shouldIsolateEndpointBuckets() throws Exception {
		final String address = "198.51.100.74";

		this.mockMvc.perform(post("/auth/register").with(remoteAddress(address))
				.contentType(MediaType.APPLICATION_JSON).content("{}"))
			.andExpect(status().isBadRequest());
		this.mockMvc.perform(post("/auth/register").with(remoteAddress(address))
				.contentType(MediaType.APPLICATION_JSON).content("{}"))
			.andExpect(status().isTooManyRequests());

		login(address).andExpect(status().isUnauthorized());
	}

	@Test
	@DisplayName("Should throttle refresh but never block logout")
	void shouldThrottleRefreshButAlwaysLogout() throws Exception {
		final String refreshAddress = "198.51.100.75";
		refresh(refreshAddress).andExpect(status().isUnauthorized());
		refresh(refreshAddress).andExpect(status().isUnauthorized());
		refresh(refreshAddress).andExpect(status().isTooManyRequests());

		final String logoutAddress = "198.51.100.76";
		logout(logoutAddress).andExpect(status().isNoContent());
		logout(logoutAddress).andExpect(status().isNoContent());
		logout(logoutAddress).andExpect(status().isNoContent())
				.andExpect(header().string("Set-Cookie", org.hamcrest.Matchers.containsString("Max-Age=0")));
	}

	@Test
	@DisplayName("Should apply login cooldown across peer addresses")
	void shouldThrottleLoginAcrossPeerAddresses() throws Exception {
		login("198.51.100.81", "target@example.com").andExpect(status().isUnauthorized());
		login("198.51.100.82", "TARGET@example.com").andExpect(status().isUnauthorized());
		login("198.51.100.83", "target@example.com").andExpect(status().isTooManyRequests())
				.andExpect(header().exists("Retry-After"))
				.andExpect(jsonPath("$.error").value("RATE_LIMIT_EXCEEDED"))
				.andExpect(jsonPath("$.message").value("Too many authentication requests. Retry later."));
	}

	@Test
	@DisplayName("Should keep resend generic when identity cooldown spans peer addresses")
	void shouldSuppressEmailResendAcrossPeerAddresses() throws Exception {
		final String email = "unknown-bombing@example.com";
		emailRequest("/auth/verify-email/resend", "198.51.100.84", email)
				.andExpect(status().isAccepted());
		emailRequest("/auth/verify-email/resend", "198.51.100.85", email.toUpperCase())
				.andExpect(status().isAccepted());
		emailRequest("/auth/verify-email/resend", "198.51.100.86", email)
				.andExpect(status().isAccepted());
		verify(this.accountLifecycleService, times(1)).resendVerification(email);

		final var bucketKeys = this.jdbcTemplate.queryForList(
				"SELECT bucket_key FROM auth_rate_limit_buckets", String.class);
		assertThat(bucketKeys).hasSize(4);
		assertThat(bucketKeys).allMatch(key -> key.matches("[0-9a-f]{64}"))
				.noneMatch(key -> key.contains("unknown-bombing"));
	}

	@Test
	@DisplayName("Should keep password reset generic across peer addresses during identity cooldown")
	void shouldSuppressPasswordResetAcrossPeerAddresses() throws Exception {
		final String email = "reset-bombing@example.com";
		emailRequest("/auth/password-reset/request", "198.51.100.89", email)
				.andExpect(status().isAccepted());
		emailRequest("/auth/password-reset/request", "198.51.100.90", email.toUpperCase())
				.andExpect(status().isAccepted());
		verify(this.accountLifecycleService, times(1)).requestPasswordReset(email);
	}

	@Test
	@DisplayName("Should throttle costly card searches")
	void shouldThrottleCardSearch() throws Exception {
		final String address = "198.51.100.88";
		this.mockMvc.perform(get("/cards/search")
						.param("name", " ")
						.param("type", " ")
						.param("rarity", " ")
						.with(remoteAddress(address)))
				.andExpect(status().isOk());
		this.mockMvc.perform(get("/cards/search").with(remoteAddress(address))
						.param("name", "Lightning")
						.param("type", "instant")
						.param("rarity", "common"))
				.andExpect(status().isOk());
		this.mockMvc.perform(get("/cards/search").with(remoteAddress(address)))
				.andExpect(status().isTooManyRequests())
				.andExpect(header().exists("Retry-After"));
	}

	@Test
	@DisplayName("Should reject encoded auth paths before handler resolution")
	void shouldRejectEncodedAuthPathBeforeHandlerResolution() throws Exception {
		final String address = "198.51.100.87";
		this.mockMvc.perform(post("/auth/%6cogin").with(remoteAddress(address))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\":\"canonical-route@example.com\",\"password\":\"wrong-password\"}"))
				.andExpect(status().isBadRequest());
	}

	@Test
	@DisplayName("Should throttle verification and password recovery routes")
	void shouldThrottleAccountActionRoutes() throws Exception {
		final String verifyAddress = "198.51.100.77";
		verifyEmail(verifyAddress, "{\"verification_token\":\"bad-token\"}")
				.andExpect(status().isNoContent());
		verifyEmail(verifyAddress, "{\"verification_token\":\"bad-token\"}")
				.andExpect(status().isTooManyRequests());

		final String resendAddress = "198.51.100.78";
		emailRequest("/auth/verify-email/resend", resendAddress, "missing@example.com")
				.andExpect(status().isAccepted());
		emailRequest("/auth/verify-email/resend", resendAddress, "missing@example.com")
				.andExpect(status().isTooManyRequests());

		final String requestAddress = "198.51.100.79";
		emailRequest("/auth/password-reset/request", requestAddress, "missing@example.com")
				.andExpect(status().isAccepted());
		emailRequest("/auth/password-reset/request", requestAddress, "missing@example.com")
				.andExpect(status().isTooManyRequests());

		final String resetAddress = "198.51.100.80";
		resetPassword(resetAddress, "{\"reset_token\":\"bad-token\",\"new_password\":\"new-secret-123\"}")
				.andExpect(status().isNoContent());
		resetPassword(resetAddress, "{\"reset_token\":\"bad-token\",\"new_password\":\"new-secret-123\"}")
				.andExpect(status().isTooManyRequests());
	}

	private org.springframework.test.web.servlet.ResultActions login(String address) throws Exception {
		return login(address, "unknown-user");
	}

	private org.springframework.test.web.servlet.ResultActions login(String address, String identifier) throws Exception {
		return this.mockMvc.perform(post("/auth/login").with(remoteAddress(address))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\":\"" + identifier + "\",\"password\":\"wrong-password\"}"));
	}

	private org.springframework.test.web.servlet.ResultActions refresh(String address) throws Exception {
		return this.mockMvc.perform(post("/auth/refresh").with(remoteAddress(address))
				.cookie(new Cookie("mtg_refresh_token", "unknown-refresh-token")));
	}

	private org.springframework.test.web.servlet.ResultActions logout(String address) throws Exception {
		return this.mockMvc.perform(post("/auth/logout").with(remoteAddress(address))
				.cookie(new Cookie("mtg_refresh_token", "unknown-refresh-token")));
	}

	private org.springframework.test.web.servlet.ResultActions verifyEmail(String address, String body)
			throws Exception {
		return this.mockMvc.perform(post("/auth/verify-email").with(remoteAddress(address))
				.contentType(MediaType.APPLICATION_JSON).content(body));
	}

	private org.springframework.test.web.servlet.ResultActions emailRequest(String path, String address, String email)
			throws Exception {
		return this.mockMvc.perform(post(path).with(remoteAddress(address)).contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"" + email + "\"}"));
	}

	private org.springframework.test.web.servlet.ResultActions resetPassword(String address, String body)
			throws Exception {
		return this.mockMvc.perform(post("/auth/password-reset").with(remoteAddress(address))
				.contentType(MediaType.APPLICATION_JSON).content(body));
	}

	private static RequestPostProcessor remoteAddress(String address) {
		return request -> {
			request.setRemoteAddr(address);
			return request;
		};
	}
}
