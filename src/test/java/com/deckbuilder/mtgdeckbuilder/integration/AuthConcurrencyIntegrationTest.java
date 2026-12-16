package com.deckbuilder.mtgdeckbuilder.integration;

import com.deckbuilder.mtgdeckbuilder.application.implement.RefreshTokenService;
import com.deckbuilder.mtgdeckbuilder.infrastructure.RefreshTokenRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.UserRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidRefreshTokenException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.UserEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.AuthRateLimitDecision;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.AuthRateLimitEndpoint;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.AuthRateLimitProperties;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.AuthRateLimitService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("Authentication concurrency and CORS preflight integration tests")
@AutoConfigureMockMvc
class AuthConcurrencyIntegrationTest extends PostgresIntegrationTest {

	@Autowired
	private RefreshTokenService refreshTokenService;

	@Autowired
	private RefreshTokenRepository refreshTokenRepository;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private AuthRateLimitService rateLimitService;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private MockMvc mockMvc;

	private Long userId;

	@BeforeEach
	void setUp() {
		this.jdbcTemplate.update("DELETE FROM auth_rate_limit_buckets");
		final UserEntity user = new UserEntity();
		user.setName("Concurrency User");
		user.setUsername("conc" + UUID.randomUUID().toString().substring(0, 8));
		user.setEmail(user.getUsername() + "@example.com");
		user.setCountry("USA");
		user.setHashedPassword("hashed-password");
		user.setRole("USER");
		user.setIsActive(true);
		user.setEmailVerifiedAt(LocalDateTime.now());
		user.setCreatedAt(LocalDateTime.now());
		this.userId = this.userRepository.save(user).getId();
	}

	@AfterEach
	void cleanUp() {
		this.jdbcTemplate.update("DELETE FROM auth_rate_limit_buckets");
		if (this.userId != null) {
			this.jdbcTemplate.update("DELETE FROM refresh_tokens WHERE user_id = ?", this.userId);
			this.userRepository.deleteById(this.userId);
		}
	}

	@Test
	@DisplayName("Should let only one concurrent refresh win and revoke the family on reuse")
	void shouldRotateConcurrentlyOnlyOnce() throws Exception {
		final String raw = this.refreshTokenService.issue(this.userId);
		final CountDownLatch ready = new CountDownLatch(2);
		final CountDownLatch start = new CountDownLatch(1);
		final ExecutorService executor = Executors.newFixedThreadPool(2);
		try {
			final Callable<Object> rotate = () -> {
				ready.countDown();
				start.await();
				try {
					return this.refreshTokenService.rotate(raw);
				} catch (InvalidRefreshTokenException exception) {
					return exception;
				}
			};
			final Future<Object> first = executor.submit(rotate);
			final Future<Object> second = executor.submit(rotate);
			ready.await();
			start.countDown();

			final List<Object> outcomes = List.of(first.get(), second.get());
			assertThat(outcomes.stream().filter(RefreshTokenService.Rotation.class::isInstance)).hasSize(1);
			assertThat(outcomes.stream().filter(InvalidRefreshTokenException.class::isInstance)).hasSize(1);
			assertThat(this.refreshTokenRepository.findAll())
				.filteredOn(token -> token.getUserId().equals(this.userId))
				.allSatisfy(token -> assertThat(token.getRevokedAt()).isNotNull());
		} finally {
			executor.shutdownNow();
		}
	}

	@Test
	@DisplayName("Should not exceed the login limit under concurrent consumption")
	void shouldNotExceedRateLimitConcurrently() throws Exception {
		final int limit = 5;
		final int attempts = 24;
		final String address = "203.0.113.55";
		final AuthRateLimitProperties.Rule rule = new AuthRateLimitProperties.Rule(limit, Duration.ofHours(1));
		final CountDownLatch ready = new CountDownLatch(attempts);
		final CountDownLatch start = new CountDownLatch(1);
		final ExecutorService executor = Executors.newFixedThreadPool(attempts);
		try {
			final List<Future<AuthRateLimitDecision>> futures = new ArrayList<>();
			for (int i = 0; i < attempts; i++) {
				futures.add(executor.submit(() -> {
					ready.countDown();
					start.await();
					return this.rateLimitService.consume(AuthRateLimitEndpoint.LOGIN, address, rule);
				}));
			}
			ready.await();
			start.countDown();
			final List<AuthRateLimitDecision> decisions = new ArrayList<>();
			for (final Future<AuthRateLimitDecision> future : futures) {
				decisions.add(future.get());
			}

			assertThat(decisions.stream().filter(AuthRateLimitDecision::allowed)).hasSize(limit);
			assertThat(decisions.stream().filter(decision -> !decision.allowed())).hasSize(attempts - limit);
			assertThat(decisions.stream().filter(decision -> !decision.allowed()))
				.allSatisfy(decision -> assertThat(decision.retryAfterSeconds()).isPositive());
		} finally {
			executor.shutdownNow();
		}
	}

	@Test
	@DisplayName("Should answer CORS preflight for allowed origins and reject others")
	void shouldAnswerPreflight() throws Exception {
		this.mockMvc.perform(options("/auth/login")
				.header("Origin", "http://localhost:3000")
				.header("Access-Control-Request-Method", "POST")
				.header("Access-Control-Request-Headers", "content-type"))
			.andExpect(status().isOk())
			.andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"))
			.andExpect(header().string("Access-Control-Allow-Credentials", "true"))
			.andExpect(header().string("Access-Control-Allow-Methods",
				org.hamcrest.Matchers.containsString("POST")));

		this.mockMvc.perform(options("/auth/login")
				.header("Origin", "https://evil.example")
				.header("Access-Control-Request-Method", "POST"))
			.andExpect(status().isForbidden())
			.andExpect(header().doesNotExist("Access-Control-Allow-Origin"))
			.andExpect(header().doesNotExist("Access-Control-Allow-Credentials"));
	}

}
