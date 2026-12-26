package com.deckbuilder.mtgdeckbuilder.integration;

import com.deckbuilder.mtgdeckbuilder.application.implement.PasswordHasher;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.AuthRateLimitEndpoint;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.AuthRateLimitMetrics;
import com.deckbuilder.mtgdeckbuilder.infrastructure.DeckRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.FormatRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CardRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.SetRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.UserRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.FormatEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.SetEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.UserEntity;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;

@DisplayName("Authorization and Visibility Integration Tests")
@Transactional
@AutoConfigureMockMvc
@TestPropertySource(properties = "management.endpoint.health.probes.enabled=true")
class SecurityIntegrationTest extends PostgresIntegrationTest {

	private static final String PASSWORD = "secret-password";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private DeckRepository deckRepository;

	@Autowired
	private FormatRepository formatRepository;

	@Autowired
	private CardRepository cardRepository;

	@Autowired
	private SetRepository setRepository;

	@Autowired
	private PasswordHasher passwordHasher;

	@Autowired
	private AuthRateLimitMetrics authRateLimitMetrics;

	@Autowired
	private ObjectMapper objectMapper;

	private UserEntity owner;
	private UserEntity other;
	private UserEntity admin;
	private FormatEntity format;
	private DeckEntity privateDraft;
	private DeckEntity publicDeck;
	private DeckEntity privatePublished;

	@BeforeEach
	void setUp() {
		this.owner = saveUser("owner", "owner@example.com", "USER");
		this.other = saveUser("other", "other@example.com", "USER");
		this.admin = saveUser("root", "root@example.com", "ADMIN");
		this.format = this.formatRepository.save(FormatEntity.builder().name("Security Test Format")
			.description("Fixture").minDeckSize(60).maxSideboardSize(15).build());
		this.privateDraft = saveDeck("Owner draft", this.owner, "draft", true);
		this.publicDeck = saveDeck("Owner public", this.owner, "published", false);
		this.privatePublished = saveDeck("Owner hidden published", this.owner, "published", true);
		saveDeck("Other draft", this.other, "draft", true);
	}

	@Test
	@DisplayName("Should list only public published decks for anonymous callers")
	void shouldListPublicDecksAnonymously() throws Exception {
		this.mockMvc.perform(get("/decks"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.decks[*].id", hasItem(this.publicDeck.getId().intValue())))
			.andExpect(jsonPath("$.decks[*].id", not(hasItem(this.privateDraft.getId().intValue()))))
			.andExpect(jsonPath("$.decks[*].id", not(hasItem(this.privatePublished.getId().intValue()))));
	}

	@Test
	@DisplayName("Should hide a published private deck from anonymous and other users")
	void shouldHidePublishedPrivateDeck() throws Exception {
		this.mockMvc.perform(get("/decks/{id}", this.privatePublished.getId()))
			.andExpect(status().isNotFound());
		this.mockMvc.perform(get("/decks/{id}/validation", this.privatePublished.getId()))
			.andExpect(status().isNotFound());
		this.mockMvc
			.perform(get("/decks/{id}", this.privatePublished.getId()).header("Authorization", bearer("other")))
			.andExpect(status().isNotFound());
		this.mockMvc
			.perform(put("/decks/{id}", this.privatePublished.getId()).header("Authorization", bearer("other"))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"deck_name\":\"Hijacked\",\"format\":" + this.format.getId() + "}"))
			.andExpect(status().isNotFound());
		this.mockMvc
			.perform(get("/decks/{id}", this.privatePublished.getId()).header("Authorization", bearer("owner")))
			.andExpect(status().isOk());
		this.mockMvc
			.perform(get("/decks/{id}", this.privatePublished.getId()).header("Authorization", bearer("root")))
			.andExpect(status().isOk());
	}

	@Test
	@DisplayName("Should hide a private draft from anonymous and other users")
	void shouldHidePrivateDraft() throws Exception {
		this.mockMvc.perform(get("/decks/{id}", this.privateDraft.getId())).andExpect(status().isNotFound());

		this.mockMvc.perform(get("/decks/{id}", this.privateDraft.getId()).header("Authorization", bearer("other")))
			.andExpect(status().isNotFound());
	}

	@Test
	@DisplayName("Should show a public deck to anonymous callers")
	void shouldShowPublicDeck() throws Exception {
		this.mockMvc.perform(get("/decks/{id}", this.publicDeck.getId()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.deck_name").value("Owner public"));
		this.mockMvc.perform(get("/decks/{id}/validation", this.publicDeck.getId()))
			.andExpect(status().isOk());
	}

	@Test
	@DisplayName("Should let the owner and admins read a private draft")
	void shouldAllowOwnerAndAdminToReadDraft() throws Exception {
		this.mockMvc.perform(get("/decks/{id}", this.privateDraft.getId()).header("Authorization", bearer("owner")))
			.andExpect(status().isOk());

		this.mockMvc.perform(get("/decks/{id}", this.privateDraft.getId()).header("Authorization", bearer("root")))
			.andExpect(status().isOk());
	}

	@Test
	@DisplayName("Should hide the validation of someone else's draft")
	void shouldHideValidationOfOtherDraft() throws Exception {
		this.mockMvc.perform(get("/decks/{id}/validation", this.privateDraft.getId()))
			.andExpect(status().isNotFound());
		this.mockMvc
			.perform(get("/decks/{id}/validation", this.privateDraft.getId()).header("Authorization", bearer("other")))
			.andExpect(status().isNotFound());
	}

	@Test
	@DisplayName("Should answer 403 when writing another user's public deck")
	void shouldForbidWritingSomeoneElsesPublicDeck() throws Exception {
		this.mockMvc
			.perform(put("/decks/{id}", this.publicDeck.getId()).header("Authorization", bearer("other"))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"deck_name\":\"Hijacked\",\"format\":" + this.format.getId() + "}"))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.error").value("FORBIDDEN"));
	}

	@Test
	@DisplayName("Should let the owner update their own draft")
	void shouldLetOwnerUpdateDraft() throws Exception {
		this.mockMvc
			.perform(put("/decks/{id}", this.privateDraft.getId()).header("Authorization", bearer("owner"))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"deck_name\":\"Renamed\",\"user_id\":" + this.other.getId() + ",\"format\":"
						+ this.format.getId() + "}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.deck_name").value("Renamed"));
		assertThat(this.deckRepository.findById(this.privateDraft.getId()).orElseThrow().getUserId())
			.isEqualTo(this.owner.getId());
	}

	@Test
	@DisplayName("Should derive the owner of a new deck from the token")
	void shouldDeriveDeckOwner() throws Exception {
		final String body = this.mockMvc
			.perform(post("/decks").header("Authorization", bearer("owner")).contentType(MediaType.APPLICATION_JSON)
				.content("{\"deck_name\":\"New deck\",\"user_id\":" + this.other.getId() + ",\"format\":"
						+ this.format.getId() + "}"))
			.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();

		final long createdId = this.objectMapper.readTree(body).get("id").asLong();
		assertThat(this.deckRepository.findById(createdId).orElseThrow().getUserId()).isEqualTo(this.owner.getId());
	}

	@Test
	@DisplayName("Should require admin to list users")
	void shouldProtectUserListing() throws Exception {
		this.mockMvc.perform(get("/users")).andExpect(status().isUnauthorized());
		this.mockMvc.perform(get("/users").header("Authorization", bearer("owner"))).andExpect(status().isForbidden());
		this.mockMvc.perform(get("/users").header("Authorization", bearer("root"))).andExpect(status().isOk());
		this.mockMvc.perform(get("/users").param("pagesize", "100")
				.param("pagenumber", String.valueOf(Integer.MAX_VALUE))
				.header("Authorization", bearer("root")))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$", org.hamcrest.Matchers.hasSize(0)));
	}

	@Test
	@DisplayName("Should expose unique card search without changing the default")
	void shouldExposeUniqueCardSearch() throws Exception {
		final SetEntity oldSet = saveSet("Security Unique Old", "sueo", LocalDate.of(2020, 1, 1));
		final SetEntity newSet = saveSet("Security Unique New", "suen", LocalDate.of(2024, 1, 1));
		final UUID oracle = UUID.randomUUID();
		final CardEntity oldCard = saveCard("Sol Unique", oracle, oldSet.getId());
		final CardEntity newCard = saveCard("Sol Unique", oracle, newSet.getId());

		this.mockMvc
			.perform(get("/cards/search").param("name", "Sol Unique").param("unique", "true")
				.param("pagesize", "5"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.total_count").value(1))
			.andExpect(jsonPath("$.cards.length()").value(1))
			.andExpect(jsonPath("$.cards[0].id").value(newCard.getId().intValue()))
			.andExpect(jsonPath("$.cards[0].oracle_id").value(oracle.toString()));

		this.mockMvc
			.perform(get("/cards/search").param("name", "Sol Unique").param("pagesize", "5"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.total_count").value(2))
			.andExpect(jsonPath("$.cards.length()").value(2))
			.andExpect(jsonPath("$.cards[*].id", hasItem(oldCard.getId().intValue())))
			.andExpect(jsonPath("$.cards[*].id", hasItem(newCard.getId().intValue())));
	}

	private SetEntity saveSet(String name, String code, LocalDate releasedAt) {
		final SetEntity set = new SetEntity();
		set.setName(name);
		set.setCode(code);
		set.setReleasedAt(releasedAt);
		return this.setRepository.save(set);
	}

	private CardEntity saveCard(String name, UUID oracle, Long setId) {
		final CardEntity card = new CardEntity();
		card.setName(name);
		card.setCmc(1);
		card.setTypeLine("Artifact");
		card.setCardType("Artifact");
		card.setRarity("common");
		card.setCardText("");
		card.setImageUrl("https://example.com/" + UUID.randomUUID() + ".jpg");
		card.setLanguage("en");
		card.setCollectorNumber("1");
		card.setCardSetId(setId);
		card.setOracleId(oracle);
		card.setScryfallId(UUID.randomUUID());
		return this.cardRepository.saveAndFlush(card);
	}

	@Test
	@DisplayName("Should let a user read only their own profile and decks")
	void shouldProtectUserResources() throws Exception {
		this.mockMvc.perform(get("/users/{id}", this.owner.getId()).header("Authorization", bearer("owner")))
			.andExpect(status().isOk());
		this.mockMvc.perform(get("/users/{id}", this.owner.getId()).header("Authorization", bearer("other")))
			.andExpect(status().isForbidden());
		this.mockMvc.perform(get("/users/{id}/decks", this.owner.getId()).header("Authorization", bearer("owner")))
			.andExpect(status().isOk());
		this.mockMvc.perform(get("/users/{id}/decks", this.owner.getId()).header("Authorization", bearer("other")))
			.andExpect(status().isForbidden());
	}

	@Test
	@DisplayName("Should require admin to delete users")
	void shouldProtectUserDeletion() throws Exception {
		final UserEntity disposable = saveUser("disposable", "disposable@example.com", "USER");

		this.mockMvc.perform(delete("/users/{id}", disposable.getId()).header("Authorization", bearer("owner")))
			.andExpect(status().isForbidden());
		this.mockMvc.perform(delete("/users/{id}", disposable.getId()).header("Authorization", bearer("root")))
			.andExpect(status().isNoContent());
	}

	@Test
	@DisplayName("Should require admin to create tags and formats")
	void shouldProtectReferenceWrites() throws Exception {
		this.mockMvc.perform(post("/tags").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"mill\"}"))
			.andExpect(status().isUnauthorized());
		this.mockMvc
			.perform(post("/tags").header("Authorization", bearer("owner")).contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"mill\"}"))
			.andExpect(status().isForbidden());
		this.mockMvc
			.perform(post("/tags").header("Authorization", bearer("root")).contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"mill\"}"))
			.andExpect(status().isCreated());

		this.mockMvc
			.perform(post("/formats").header("Authorization", bearer("owner")).contentType(MediaType.APPLICATION_JSON)
				.content("{\"format_name\":\"Test format\"}"))
			.andExpect(status().isForbidden());
		this.mockMvc
			.perform(post("/formats").header("Authorization", bearer("root")).contentType(MediaType.APPLICATION_JSON)
				.content("{\"format_name\":\"Test format\"}"))
			.andExpect(status().isCreated());
	}

	@Test
	@DisplayName("Should keep card reads public")
	void shouldKeepCardReadsPublic() throws Exception {
		this.mockMvc.perform(get("/cards")).andExpect(status().isOk());
	}

	@Test
	@DisplayName("Should expose health publicly and restrict metrics to administrators")
	void shouldProtectActuatorMetrics() throws Exception {
		this.authRateLimitMetrics.record(AuthRateLimitEndpoint.LOGIN, true);

		this.mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
		this.mockMvc.perform(get("/actuator/health/readiness"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.components").doesNotExist());
		this.mockMvc.perform(get("/actuator/health/liveness"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.components").doesNotExist());
		this.mockMvc.perform(get("/actuator/metrics/auth.rate_limit.allowed"))
			.andExpect(status().isUnauthorized());
		this.mockMvc.perform(get("/actuator/metrics/auth.rate_limit.allowed")
				.header("Authorization", bearer("root")))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.name").value("auth.rate_limit.allowed"));
	}

	@Test
	@DisplayName("Should allow only configured browser origins with credentials")
	void shouldApplyCorsAllowlist() throws Exception {
		this.mockMvc.perform(get("/cards").header("Origin", "http://localhost:3000"))
			.andExpect(status().isOk())
			.andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"))
			.andExpect(header().string("Access-Control-Allow-Credentials", "true"))
			.andExpect(header().string("Access-Control-Expose-Headers", "Retry-After"));

		this.mockMvc
			.perform(post("/auth/login").header("Origin", "http://localhost:3000")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\":\"owner\",\"password\":\"" + PASSWORD + "\"}"))
			.andExpect(status().isOk())
			.andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"))
			.andExpect(header().string("Access-Control-Allow-Credentials", "true"))
			.andExpect(header().exists("Set-Cookie"));

		this.mockMvc.perform(get("/cards").header("Origin", "https://evil.example"))
			.andExpect(status().isForbidden())
			.andExpect(header().doesNotExist("Access-Control-Allow-Origin"))
			.andExpect(header().doesNotExist("Access-Control-Allow-Credentials"));

		this.mockMvc
			.perform(post("/auth/login").header("Origin", "https://evil.example")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\":\"owner\",\"password\":\"" + PASSWORD + "\"}"))
			.andExpect(status().isForbidden())
			.andExpect(header().doesNotExist("Set-Cookie"));
	}

	private UserEntity saveUser(String username, String email, String role) {
		final UserEntity entity = new UserEntity();
		entity.setName(username);
		entity.setUsername(username);
		entity.setEmail(email);
		entity.setCountry("USA");
		entity.setHashedPassword(this.passwordHasher.hash(PASSWORD));
		entity.setRole(role);
		entity.setIsActive(true);
		entity.setEmailVerifiedAt(LocalDateTime.now());
		entity.setCreatedAt(LocalDateTime.now());
		return this.userRepository.save(entity);
	}

	private DeckEntity saveDeck(String name, UserEntity user, String status, boolean isPrivate) {
		final DeckEntity deck = new DeckEntity();
		deck.setName(name);
		deck.setUserId(user.getId());
		deck.setFormatId(this.format.getId());
		deck.setStatus(status);
		deck.setIsPrivate(isPrivate);
		deck.setCreated(LocalDateTime.now());
		deck.setModified(LocalDateTime.now());
		return this.deckRepository.save(deck);
	}

	private String bearer(String username) throws Exception {
		final String body = this.mockMvc
			.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\":\"" + username + "\",\"password\":\"" + PASSWORD + "\"}"))
			.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
		return "Bearer " + this.objectMapper.readTree(body).get("access_token").asText();
	}
}
