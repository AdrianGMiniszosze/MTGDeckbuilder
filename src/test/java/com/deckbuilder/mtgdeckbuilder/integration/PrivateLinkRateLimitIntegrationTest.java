package com.deckbuilder.mtgdeckbuilder.integration;

import com.deckbuilder.mtgdeckbuilder.infrastructure.DeckRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.DeckShareLinkRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.FormatRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.UserRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckShareLinkEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.FormatEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.UserEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.JwtService;
import com.deckbuilder.mtgdeckbuilder.model.User;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("Private share-link rate limit integration tests")
@AutoConfigureMockMvc
@TestPropertySource(properties = {
		"app.security.rate-limit.enabled=true",
		"app.security.rate-limit.shared-deck-read-limit=1",
		"app.security.rate-limit.shared-deck-read-window=PT1H",
		"app.security.rate-limit.shared-deck-copy-limit=1",
		"app.security.rate-limit.shared-deck-copy-window=PT1H"
})
class PrivateLinkRateLimitIntegrationTest extends PostgresIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private MeterRegistry meterRegistry;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private DeckRepository deckRepository;

	@Autowired
	private FormatRepository formatRepository;

	@Autowired
	private DeckShareLinkRepository shareLinkRepository;

	@Autowired
	private JwtService jwtService;

	private String token;
	private UserEntity owner;

	@BeforeEach
	void setUp() throws Exception {
		this.jdbcTemplate.update("DELETE FROM auth_rate_limit_buckets");
		final String suffix = UUID.randomUUID().toString().substring(0, 8);
		final UserEntity owner = new UserEntity();
		owner.setName("rlowner" + suffix);
		owner.setUsername("rlowner" + suffix);
		owner.setEmail("rlowner" + suffix + "@example.com");
		owner.setCountry("USA");
		owner.setHashedPassword("hash");
		owner.setRole("USER");
		owner.setIsActive(true);
		owner.setEmailVerifiedAt(LocalDateTime.now());
		owner.setCreatedAt(LocalDateTime.now());
		final UserEntity savedOwner = this.userRepository.save(owner);
		this.owner = savedOwner;
		final FormatEntity format = this.formatRepository.save(FormatEntity.builder()
			.name("Rate Limit " + suffix)
			.minDeckSize(0)
			.tracksLegality(false)
			.build());
		final DeckEntity deck = new DeckEntity();
		deck.setName("Rate Limit Shared");
		deck.setUserId(savedOwner.getId());
		deck.setFormatId(format.getId());
		deck.setStatus("draft");
		deck.setIsPrivate(true);
		final DeckEntity savedDeck = this.deckRepository.saveAndFlush(deck);
		this.token = "rate-limit-token-" + suffix;
		final DeckShareLinkEntity link = new DeckShareLinkEntity();
		link.setDeckId(savedDeck.getId());
		link.setTokenHash(hash(this.token));
		link.setCreatedBy(savedOwner.getId());
		link.setCreatedAt(LocalDateTime.now().minusMinutes(1));
		link.setExpiresAt(LocalDateTime.now().plusDays(1));
		this.shareLinkRepository.saveAndFlush(link);
	}

	@Test
	@DisplayName("Should throttle shared deck reads and copies with 429 and Retry-After")
	void shouldThrottleSharedEndpoints() throws Exception {
		this.mockMvc.perform(get("/shared/decks/{token}", this.token).with(request -> {
				request.setRemoteAddr("198.51.100.201");
				return request;
			}))
			.andExpect(status().isOk());
		this.mockMvc.perform(get("/shared/decks/{token}", this.token).with(request -> {
				request.setRemoteAddr("198.51.100.201");
				return request;
			}))
			.andExpect(status().isTooManyRequests())
			.andExpect(header().exists("Retry-After"))
			.andExpect(jsonPath("$.error").value("RATE_LIMIT_EXCEEDED"));
		assertThat(this.meterRegistry.get("auth.rate_limit.rejected").tag("endpoint", "shared_deck_read")
			.counter().count()).isGreaterThanOrEqualTo(1);

		final String bearer = "Bearer " + this.jwtService.issueAccessToken(User.builder()
			.id(this.owner.getId())
			.username(this.owner.getUsername())
			.role(this.owner.getRole())
			.build());
		this.mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
				.post("/shared/decks/{token}/copy", this.token)
				.header("Authorization", bearer)
				.contentType(org.springframework.http.MediaType.APPLICATION_JSON))
			.andExpect(status().isCreated());
		this.mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
				.post("/shared/decks/{token}/copy", this.token)
				.header("Authorization", bearer)
				.contentType(org.springframework.http.MediaType.APPLICATION_JSON))
			.andExpect(status().isTooManyRequests())
			.andExpect(header().exists("Retry-After"));
	}

	private static String hash(String value) throws Exception {
		return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
			.digest(value.getBytes(StandardCharsets.UTF_8)));
	}
}
