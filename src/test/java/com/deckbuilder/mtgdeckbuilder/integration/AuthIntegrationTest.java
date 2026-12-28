package com.deckbuilder.mtgdeckbuilder.integration;

import com.deckbuilder.mtgdeckbuilder.application.implement.PasswordHasher;
import com.deckbuilder.mtgdeckbuilder.infrastructure.RefreshTokenRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.UserRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.AuthEmailOutboxRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.UserEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.AuthEmailOutboxWorker;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.JwtProperties;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.TestPropertySource;
import org.springframework.mail.SimpleMailMessage;
import org.mockito.ArgumentCaptor;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("Authentication API Integration Tests")
@AutoConfigureMockMvc
@TestPropertySource(properties = {
		"app.security.rate-limit.login-limit=1000",
		"app.security.rate-limit.login-window=PT1H",
		"app.security.rate-limit.password-change-limit=1000",
		"app.security.rate-limit.password-change-window=PT1H",
		"app.security.rate-limit.email-change-limit=1000",
		"app.security.rate-limit.email-change-window=PT1H",
		"app.security.rate-limit.email-change-confirm-limit=1000",
		"app.security.rate-limit.email-change-confirm-window=PT1H",
		"app.security.email.outbox.poll-delay=PT1H"
})
class AuthIntegrationTest extends PostgresIntegrationTest {

	private static final String REFRESH_COOKIE = "mtg_refresh_token";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private RefreshTokenRepository refreshTokenRepository;

	@Autowired
	private AuthEmailOutboxRepository emailOutboxRepository;

	@Autowired
	private AuthEmailOutboxWorker emailOutboxWorker;

	@Autowired
	private PasswordHasher passwordHasher;

	@Autowired
	private JwtProperties jwtProperties;

	@Autowired
	private ObjectMapper objectMapper;

	@MockitoBean
	private JavaMailSender mailSender;

	private UserEntity user;

	@AfterEach
	void cleanUp() {
		this.emailOutboxRepository.deleteAll();
		this.userRepository.findByUsernameIgnoreCase("janedoe").ifPresent(this.userRepository::delete);
		if (this.user != null) {
			this.userRepository.deleteById(this.user.getId());
		}
	}

	@BeforeEach
	void setUp() {
		final UserEntity entity = new UserEntity();
		entity.setName("John Doe");
		entity.setUsername("johndoe");
		entity.setEmail("john@example.com");
		entity.setCountry("USA");
		entity.setHashedPassword(this.passwordHasher.hash("secret-password"));
		entity.setRole("USER");
		entity.setIsActive(true);
		entity.setEmailVerifiedAt(LocalDateTime.now());
		entity.setCreatedAt(LocalDateTime.now());
		this.user = this.userRepository.save(entity);
	}

	@Test
	@DisplayName("Should register a new user with a hashed password")
	void shouldRegister() throws Exception {
		this.mockMvc
			.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
					{"name":"Jane Doe","username":"janedoe","email":"jane@example.com","country":"USA",
					 "password":"another-secret"}
					"""))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.username").value("janedoe"))
			.andExpect(jsonPath("$.email_verified").value(false))
			.andExpect(jsonPath("$.hashed_password").doesNotExist());

		final UserEntity created = this.userRepository.findByUsernameIgnoreCase("janedoe").orElseThrow();
		assertThat(created.getRole()).isEqualTo("USER");
		assertThat(created.getIsActive()).isTrue();
		assertThat(created.getHashedPassword()).isNotEqualTo("another-secret");
		assertThat(this.passwordHasher.matches("another-secret", created.getHashedPassword())).isTrue();
		assertThat(created.getEmailVerifiedAt()).isNull();

		assertThat(this.emailOutboxRepository.count()).isEqualTo(1);
		org.mockito.Mockito.verifyNoInteractions(this.mailSender);
		this.emailOutboxWorker.processDueMessages();
		final ArgumentCaptor<SimpleMailMessage> mail = ArgumentCaptor.forClass(SimpleMailMessage.class);
		org.mockito.Mockito.verify(this.mailSender).send(mail.capture());
		final String token = tokenFromEmail(mail.getValue());
		this.mockMvc
			.perform(post("/auth/verify-email").contentType(MediaType.APPLICATION_JSON)
				.content("{\"verification_token\":\"" + token + "\"}"))
			.andExpect(status().isNoContent());
		assertThat(this.userRepository.findByUsernameIgnoreCase("janedoe").orElseThrow().getEmailVerifiedAt()).isNotNull();
		this.mockMvc
			.perform(post("/auth/verify-email").contentType(MediaType.APPLICATION_JSON)
				.content("{\"verification_token\":\"" + token + "\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("INVALID_ACTION_TOKEN"));
	}

	@Test
	@DisplayName("Should reject a duplicate username")
	void shouldRejectDuplicateUsername() throws Exception {
		this.mockMvc
			.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
					{"name":"Other","username":"johndoe","email":"other@example.com","country":"USA",
					 "password":"another-secret"}
					"""))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.error").value("USER_ALREADY_EXISTS"));
	}

	@Test
	@DisplayName("Should reject a short password")
	void shouldRejectShortPassword() throws Exception {
		this.mockMvc
			.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
					{"name":"Short","username":"shorty","email":"short@example.com","country":"USA",
					 "password":"123"}
					"""))
			.andExpect(status().isBadRequest());
	}

	@Test
	@DisplayName("Should log in with an access token in the body and a refresh cookie")
	void shouldLogin() throws Exception {
		final MvcResult result = this.mockMvc
			.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\":\"johndoe\",\"password\":\"secret-password\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.access_token").isNotEmpty())
			.andExpect(jsonPath("$.refresh_token").doesNotExist())
			.andExpect(jsonPath("$.token_type").value("Bearer"))
			.andExpect(jsonPath("$.expires_in").value(900))
			.andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
			.andReturn();

		assertRefreshCookie(result.getResponse().getHeader(HttpHeaders.SET_COOKIE));
		assertThat(this.userRepository.findById(this.user.getId()).orElseThrow().getLastLogin()).isNotNull();
	}

	@Test
	@DisplayName("Should log in with the email address")
	void shouldLoginWithEmail() throws Exception {
		this.mockMvc
			.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\":\"john@example.com\",\"password\":\"secret-password\"}"))
			.andExpect(status().isOk());
	}

	@Test
	@DisplayName("Should resolve a login identifier ignoring case")
	void shouldLoginIgnoringIdentifierCase() throws Exception {
		this.mockMvc
			.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\":\"JOHNDOE\",\"password\":\"secret-password\"}"))
			.andExpect(status().isOk());
		this.mockMvc
			.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\":\"JOHN@EXAMPLE.COM\",\"password\":\"secret-password\"}"))
			.andExpect(status().isOk());
	}

	@Test
	@DisplayName("Should block login until email is verified and allow resending")
	void shouldRequireEmailVerification() throws Exception {
		this.user.setEmailVerifiedAt(null);
		this.userRepository.save(this.user);

		this.mockMvc
			.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\":\"johndoe\",\"password\":\"secret-password\"}"))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.error").value("EMAIL_NOT_VERIFIED"))
			.andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
		assertThat(this.userRepository.findById(this.user.getId()).orElseThrow().getLastLogin()).isNull();

		this.mockMvc
			.perform(post("/auth/verify-email/resend").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"john@example.com\"}"))
			.andExpect(status().isAccepted())
			.andExpect(content().string(""));
		assertThat(this.emailOutboxRepository.count()).isEqualTo(1);
		org.mockito.Mockito.verifyNoInteractions(this.mailSender);
		this.emailOutboxWorker.processDueMessages();
		final ArgumentCaptor<SimpleMailMessage> mail = ArgumentCaptor.forClass(SimpleMailMessage.class);
		org.mockito.Mockito.verify(this.mailSender).send(mail.capture());
		final String token = tokenFromEmail(mail.getValue());
		this.mockMvc
			.perform(post("/auth/verify-email").contentType(MediaType.APPLICATION_JSON)
				.content("{\"verification_token\":\"" + token + "\"}"))
			.andExpect(status().isNoContent());
		this.mockMvc
			.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\":\"johndoe\",\"password\":\"secret-password\"}"))
			.andExpect(status().isOk());
	}

	@Test
	@DisplayName("Should reject a wrong password without clearing an existing cookie")
	void shouldRejectWrongPassword() throws Exception {
		this.mockMvc
			.perform(post("/auth/login").cookie(new Cookie(REFRESH_COOKIE, "existing-session"))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\":\"johndoe\",\"password\":\"nope\"}"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.error").value("INVALID_CREDENTIALS"))
			.andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
	}

	@Test
	@DisplayName("Should reject an unknown user without revealing it")
	void shouldRejectUnknownUser() throws Exception {
		this.mockMvc
			.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\":\"ghost\",\"password\":\"nope\"}"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.error").value("INVALID_CREDENTIALS"));
	}

	@Test
	@DisplayName("Should reject a disabled account")
	void shouldRejectDisabledAccount() throws Exception {
		this.user.setIsActive(false);
		this.userRepository.save(this.user);

		this.mockMvc
			.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\":\"johndoe\",\"password\":\"secret-password\"}"))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.error").value("ACCOUNT_DISABLED"));
	}

	@Test
	@DisplayName("Should revoke rotated sessions when account is disabled")
	void shouldRevokeSessionsForDisabledAccount() throws Exception {
		final String refresh = loginCookie();
		this.user.setIsActive(false);
		this.userRepository.save(this.user);

		this.mockMvc
			.perform(post("/auth/refresh").cookie(new Cookie(REFRESH_COOKIE, refresh)))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.error").value("ACCOUNT_DISABLED"))
			.andExpect(header().string(HttpHeaders.SET_COOKIE, org.hamcrest.Matchers.containsString("Max-Age=0")));

		assertThat(this.refreshTokenRepository.findAll())
			.filteredOn(token -> token.getUserId().equals(this.user.getId()))
			.allSatisfy(token -> assertThat(token.getRevokedAt()).isNotNull());
	}

	@Test
	@DisplayName("Should clear the cookie when the account email is no longer verified")
	void shouldClearCookieForUnverifiedAccount() throws Exception {
		final String refresh = loginCookie();
		this.user.setEmailVerifiedAt(null);
		this.userRepository.save(this.user);

		this.mockMvc
			.perform(post("/auth/refresh").cookie(new Cookie(REFRESH_COOKIE, refresh)))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.error").value("EMAIL_NOT_VERIFIED"))
			.andExpect(header().string(HttpHeaders.SET_COOKIE, org.hamcrest.Matchers.containsString("Max-Age=0")));
	}

	@Test
	@DisplayName("Should rotate the refresh cookie and reject its reuse")
	void shouldRotateRefreshToken() throws Exception {
		final String refresh = loginCookie();

		final MvcResult rotated = this.mockMvc
			.perform(post("/auth/refresh").cookie(new Cookie(REFRESH_COOKIE, refresh)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.access_token").isNotEmpty())
			.andExpect(jsonPath("$.refresh_token").doesNotExist())
			.andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
			.andReturn();

		final String newRefresh = cookieValue(rotated.getResponse().getHeader(HttpHeaders.SET_COOKIE));
		assertThat(newRefresh).isNotEqualTo(refresh);

		// Replaying the old token is treated as theft and revokes every session.
		this.mockMvc
			.perform(post("/auth/refresh").cookie(new Cookie(REFRESH_COOKIE, refresh)))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.error").value("INVALID_REFRESH_TOKEN"))
			.andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.not(
					org.hamcrest.Matchers.containsString(refresh))))
			.andExpect(header().string(HttpHeaders.SET_COOKIE, org.hamcrest.Matchers.containsString("Max-Age=0")))
			.andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"));

		this.mockMvc
			.perform(post("/auth/refresh").cookie(new Cookie(REFRESH_COOKIE, newRefresh)))
			.andExpect(status().isUnauthorized());
	}

	@Test
	@DisplayName("Should reject a refresh without a cookie and clear it")
	void shouldRejectRefreshWithoutCookie() throws Exception {
		this.mockMvc
			.perform(post("/auth/refresh"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.error").value("INVALID_REFRESH_TOKEN"))
			.andExpect(header().string(HttpHeaders.SET_COOKIE, org.hamcrest.Matchers.containsString("Max-Age=0")))
			.andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"));
	}

	@Test
	@DisplayName("Should revoke the refresh token and clear the cookie on logout")
	void shouldLogout() throws Exception {
		final String refresh = loginCookie();

		this.mockMvc
			.perform(post("/auth/logout").cookie(new Cookie(REFRESH_COOKIE, refresh)))
			.andExpect(status().isNoContent())
			.andExpect(header().string(HttpHeaders.SET_COOKIE, org.hamcrest.Matchers.containsString("Max-Age=0")))
			.andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"));

		this.mockMvc
			.perform(post("/auth/refresh").cookie(new Cookie(REFRESH_COOKIE, refresh)))
			.andExpect(status().isUnauthorized());
	}

	@Test
	@DisplayName("Should still log out with an expired access token and a valid refresh cookie")
	void shouldLogoutWithExpiredAccessToken() throws Exception {
		final String refresh = loginCookie();
		final String expiredAccess = this.expiredAccessToken();

		this.mockMvc
			.perform(post("/auth/logout")
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + expiredAccess)
				.cookie(new Cookie(REFRESH_COOKIE, refresh)))
			.andExpect(status().isNoContent())
			.andExpect(header().string(HttpHeaders.SET_COOKIE, org.hamcrest.Matchers.containsString("Max-Age=0")))
			.andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"));

		this.mockMvc
			.perform(post("/auth/refresh").cookie(new Cookie(REFRESH_COOKIE, refresh)))
			.andExpect(status().isUnauthorized());
	}

	private String expiredAccessToken() {
		final Instant now = Instant.now();
		final JwtClaimsSet claims = JwtClaimsSet.builder()
			.issuer(this.jwtProperties.getIssuer())
			.subject(this.user.getUsername())
			.issuedAt(now.minus(2, ChronoUnit.HOURS))
			.expiresAt(now.minus(1, ChronoUnit.HOURS))
			.claim("uid", this.user.getId())
			.claim("role", this.user.getRole())
			.build();
		final SecretKey key = new SecretKeySpec(
				this.jwtProperties.getSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
		final NimbusJwtEncoder encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
		return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
			.getTokenValue();
	}

	@Test
	@DisplayName("Should make logout idempotent without a cookie")
	void shouldLogoutWithoutCookie() throws Exception {
		this.mockMvc
			.perform(post("/auth/logout"))
			.andExpect(status().isNoContent())
			.andExpect(header().string(HttpHeaders.SET_COOKIE, org.hamcrest.Matchers.containsString("Max-Age=0")));
	}

	@Test
	@DisplayName("Should reset password without revealing whether the email exists")
	void shouldResetPassword() throws Exception {
		final String oldRefresh = loginCookie();
		this.user.setEmailVerifiedAt(null);
		this.userRepository.save(this.user);

		this.mockMvc
			.perform(post("/auth/password-reset/request").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"missing@example.com\"}"))
			.andExpect(status().isAccepted())
			.andExpect(content().string(""));
		this.mockMvc
			.perform(post("/auth/password-reset/request").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"john@example.com\"}"))
			.andExpect(status().isAccepted())
			.andExpect(content().string(""));

		assertThat(this.emailOutboxRepository.count()).isEqualTo(1);
		org.mockito.Mockito.verifyNoInteractions(this.mailSender);
		this.emailOutboxWorker.processDueMessages();
		final ArgumentCaptor<SimpleMailMessage> mail = ArgumentCaptor.forClass(SimpleMailMessage.class);
		org.mockito.Mockito.verify(this.mailSender).send(mail.capture());
		final String resetToken = tokenFromEmail(mail.getValue());
		this.mockMvc
			.perform(post("/auth/password-reset").contentType(MediaType.APPLICATION_JSON)
				.content("{\"reset_token\":\"" + resetToken + "\",\"new_password\":\"new-secret-456\"}"))
			.andExpect(status().isNoContent())
			.andExpect(header().string(HttpHeaders.SET_COOKIE, org.hamcrest.Matchers.containsString("Max-Age=0")));
		assertThat(this.userRepository.findById(this.user.getId()).orElseThrow().getEmailVerifiedAt()).isNotNull();
		this.mockMvc
			.perform(post("/auth/refresh").cookie(new Cookie(REFRESH_COOKIE, oldRefresh)))
			.andExpect(status().isUnauthorized());
		this.mockMvc
			.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\":\"johndoe\",\"password\":\"secret-password\"}"))
			.andExpect(status().isUnauthorized());
		this.mockMvc
			.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\":\"johndoe\",\"password\":\"new-secret-456\"}"))
			.andExpect(status().isOk());
	}

	@Test
	@DisplayName("Should change the password after proving the current one and revoke every session")
	void shouldChangePassword() throws Exception {
		final MvcResult loginResult = loginResult();
		final String access = this.objectMapper.readTree(loginResult.getResponse().getContentAsString())
			.get("access_token").asText();
		final String oldRefresh = cookieValue(loginResult.getResponse().getHeader(HttpHeaders.SET_COOKIE));

		this.mockMvc
			.perform(post("/auth/password").header(HttpHeaders.AUTHORIZATION, "Bearer " + access)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"current_password\":\"secret-password\",\"new_password\":\"new-secret-456\"}"))
			.andExpect(status().isNoContent())
			.andExpect(header().string(HttpHeaders.SET_COOKIE, org.hamcrest.Matchers.containsString("Max-Age=0")));

		this.mockMvc
			.perform(post("/auth/refresh").cookie(new Cookie(REFRESH_COOKIE, oldRefresh)))
			.andExpect(status().isUnauthorized());
		this.mockMvc
			.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\":\"johndoe\",\"password\":\"secret-password\"}"))
			.andExpect(status().isUnauthorized());
		this.mockMvc
			.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\":\"johndoe\",\"password\":\"new-secret-456\"}"))
			.andExpect(status().isOk());
	}

	@Test
	@DisplayName("Should reject a credential change with the wrong current password")
	void shouldRejectWrongCurrentPassword() throws Exception {
		final String access = login().get("access_token").asText();

		this.mockMvc
			.perform(post("/auth/password").header(HttpHeaders.AUTHORIZATION, "Bearer " + access)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"current_password\":\"wrong-password\",\"new_password\":\"new-secret-456\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("INVALID_CURRENT_PASSWORD"));
		this.mockMvc
			.perform(post("/auth/email").header(HttpHeaders.AUTHORIZATION, "Bearer " + access)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"current_password\":\"wrong-password\",\"new_email\":\"new@example.com\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("INVALID_CURRENT_PASSWORD"));
	}

	@Test
	@DisplayName("Should change the email only after the new address confirms the token")
	void shouldChangeEmailWithDoubleOptIn() throws Exception {
		final MvcResult loginResult = loginResult();
		final String access = this.objectMapper.readTree(loginResult.getResponse().getContentAsString())
			.get("access_token").asText();
		final String oldRefresh = cookieValue(loginResult.getResponse().getHeader(HttpHeaders.SET_COOKIE));

		this.mockMvc
			.perform(post("/auth/email").header(HttpHeaders.AUTHORIZATION, "Bearer " + access)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"current_password\":\"secret-password\",\"new_email\":\"new@example.com\"}"))
			.andExpect(status().isAccepted());

		final UserEntity pending = this.userRepository.findById(this.user.getId()).orElseThrow();
		assertThat(pending.getEmail()).isEqualTo("john@example.com");
		assertThat(pending.getPendingEmail()).isEqualTo("new@example.com");
		assertThat(pending.getEmailVerifiedAt()).isNotNull();

		assertThat(this.emailOutboxRepository.count()).isEqualTo(2);
		org.mockito.Mockito.verifyNoInteractions(this.mailSender);
		this.emailOutboxWorker.processDueMessages();
		final ArgumentCaptor<SimpleMailMessage> mail = ArgumentCaptor.forClass(SimpleMailMessage.class);
		org.mockito.Mockito.verify(this.mailSender, org.mockito.Mockito.times(2)).send(mail.capture());
		final SimpleMailMessage changeMail = mail.getAllValues().stream()
			.filter(message -> java.util.Arrays.asList(message.getTo()).contains("new@example.com"))
			.findFirst().orElseThrow();
		final String changeToken = tokenFromEmail(changeMail);

		this.mockMvc
			.perform(post("/auth/email/confirm").contentType(MediaType.APPLICATION_JSON)
				.content("{\"change_token\":\"" + changeToken + "\"}"))
			.andExpect(status().isNoContent())
			.andExpect(header().string(HttpHeaders.SET_COOKIE, org.hamcrest.Matchers.containsString("Max-Age=0")));

		final UserEntity changed = this.userRepository.findById(this.user.getId()).orElseThrow();
		assertThat(changed.getEmail()).isEqualTo("new@example.com");
		assertThat(changed.getPendingEmail()).isNull();
		assertThat(changed.getEmailVerifiedAt()).isNotNull();

		this.mockMvc
			.perform(post("/auth/refresh").cookie(new Cookie(REFRESH_COOKIE, oldRefresh)))
			.andExpect(status().isUnauthorized());
		this.mockMvc
			.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\":\"john@example.com\",\"password\":\"secret-password\"}"))
			.andExpect(status().isUnauthorized());
		this.mockMvc
			.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\":\"new@example.com\",\"password\":\"secret-password\"}"))
			.andExpect(status().isOk());

		// A consumed token cannot be replayed.
		this.mockMvc
			.perform(post("/auth/email/confirm").contentType(MediaType.APPLICATION_JSON)
				.content("{\"change_token\":\"" + changeToken + "\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("INVALID_ACTION_TOKEN"));
	}

	@Test
	@DisplayName("Should return the current user for a valid access token")
	void shouldReturnCurrentUser() throws Exception {
		final String access = login().get("access_token").asText();

		this.mockMvc.perform(get("/auth/me").header("Authorization", "Bearer " + access))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.username").value("johndoe"))
			.andExpect(jsonPath("$.email_verified").value(true))
			.andExpect(jsonPath("$.hashed_password").doesNotExist());
	}

	@Test
	@DisplayName("Should reject /auth/me without or with a bad token")
	void shouldRejectCurrentUserWithoutToken() throws Exception {
		this.mockMvc.perform(get("/auth/me")).andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.error").value("UNAUTHORIZED"));

		this.mockMvc.perform(get("/auth/me").header("Authorization", "Bearer not-a-token"))
			.andExpect(status().isUnauthorized());
	}

	@Test
	@DisplayName("Should keep password reset response generic when SMTP delivery fails")
	void shouldKeepPasswordResetGenericWhenSmtpFails() throws Exception {
		org.mockito.Mockito.doThrow(new org.springframework.mail.MailSendException("smtp unavailable"))
				.when(this.mailSender).send(org.mockito.ArgumentMatchers.any(SimpleMailMessage.class));

		this.mockMvc
			.perform(post("/auth/password-reset/request").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"john@example.com\"}"))
			.andExpect(status().isAccepted())
			.andExpect(content().string(""));

		assertThat(this.emailOutboxRepository.count()).isEqualTo(1);
		org.mockito.Mockito.verifyNoInteractions(this.mailSender);
		this.emailOutboxWorker.processDueMessages();
		assertThat(this.emailOutboxRepository.findAll().getFirst().getStatus().name()).isEqualTo("PENDING");
	}

	private JsonNode login() throws Exception {
		return this.objectMapper.readTree(loginResult().getResponse().getContentAsString());
	}

	private String loginCookie() throws Exception {
		return cookieValue(loginResult().getResponse().getHeader(HttpHeaders.SET_COOKIE));
	}

	private MvcResult loginResult() throws Exception {
		return this.mockMvc
			.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\":\"johndoe\",\"password\":\"secret-password\"}"))
			.andExpect(status().isOk()).andReturn();
	}

	private static String cookieValue(String setCookie) {
		assertThat(setCookie).isNotNull().startsWith(REFRESH_COOKIE + "=");
		return setCookie.substring((REFRESH_COOKIE + "=").length(), setCookie.indexOf(';'));
	}

	private static void assertRefreshCookie(String setCookie) {
		assertThat(setCookie).isNotNull();
		assertThat(setCookie).contains(REFRESH_COOKIE + "=", "Path=/auth", "Max-Age=604800", "HttpOnly",
				"SameSite=Strict");
		// The testcontainers profile runs over plain HTTP, like local development.
		assertThat(setCookie).doesNotContain("Secure");
	}

	private static String tokenFromEmail(SimpleMailMessage message) {
		final Matcher matcher = Pattern.compile("#token=([A-Za-z0-9_-]+)").matcher(message.getText());
		assertThat(matcher.find()).isTrue();
		return matcher.group(1);
	}
}
