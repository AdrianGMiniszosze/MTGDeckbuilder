package com.deckbuilder.mtgdeckbuilder.integration;

import com.deckbuilder.mtgdeckbuilder.application.DeckFolderService;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CardInDeckRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CardRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.DeckCommanderRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.DeckRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.DeckShareLinkRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.FormatRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.UserRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardInDeckEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckCommanderEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckShareLinkEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.FormatEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.UserEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.JwtService;
import com.deckbuilder.mtgdeckbuilder.model.User;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("Private deck share links HTTP integration tests")
@Transactional
@AutoConfigureMockMvc
class DeckShareLinkHttpIntegrationTest extends PostgresIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private DeckRepository deckRepository;

	@Autowired
	private DeckShareLinkRepository shareLinkRepository;

	@Autowired
	private CardRepository cardRepository;

	@Autowired
	private CardInDeckRepository cardInDeckRepository;

	@Autowired
	private DeckCommanderRepository deckCommanderRepository;

	@Autowired
	private FormatRepository formatRepository;

	@Autowired
	private DeckFolderService deckFolderService;

	@Autowired
	private JwtService jwtService;

	private UserEntity owner;
	private UserEntity other;
	private UserEntity admin;
	private FormatEntity format;
	private CardEntity bolt;
	private CardEntity bear;
	private CardEntity companion;
	private DeckEntity deck;
	private Long folderId;

	@BeforeEach
	void setUp() {
		final String suffix = UUID.randomUUID().toString().substring(0, 8);
		this.owner = saveUser("shareowner" + suffix, "shareowner" + suffix + "@example.com", "USER");
		this.other = saveUser("shareother" + suffix, "shareother" + suffix + "@example.com", "USER");
		this.admin = saveUser("shareadmin" + suffix, "shareadmin" + suffix + "@example.com", "ADMIN");
		this.format = this.formatRepository.save(FormatEntity.builder()
			.name("Share Format " + suffix)
			.description("Share fixture")
			.minDeckSize(0)
			.maxCopies(4)
			.tracksLegality(false)
			.build());
		this.bolt = saveCard("Share Bolt " + suffix, "Instant", 1);
		this.bear = saveCard("Share Bear " + suffix, "Creature", 2);
		this.companion = saveCard("Lurrus of the Dream-Den", "Creature", 2);
		this.folderId = this.deckFolderService.create(this.owner.getId(), "Share Folder " + suffix, null).getId();
		this.deck = saveDeck("Share Deck", this.owner, "draft", true);
		this.deck.setDescription("Shared description");
		this.deck.setTournament("Local test");
		this.deck.setCompanionCardId(this.companion.getId());
		this.deck.setCoverCardId(this.bolt.getId());
		this.deck.setCoverManual(true);
		this.deck.setFolderId(this.folderId);
		this.deck.setShareUrl("https://legacy.example/should-not-leak");
		this.deck = this.deckRepository.saveAndFlush(this.deck);
		final LocalDateTime base = LocalDateTime.of(2025, 1, 1, 10, 0);
		addRow(this.deck, this.bolt, 2, "main", "nonfoil", base);
		addRow(this.deck, this.bolt, 1, "main", "foil", base.plusMinutes(1));
		addRow(this.deck, this.bear, 1, "main", "nonfoil", base.plusMinutes(2));
		addRow(this.deck, this.bear, 3, "sideboard", "nonfoil", base.plusMinutes(2));
		addRow(this.deck, this.bear, 1, "maybeboard", "etched", base.plusMinutes(3));
		this.deckCommanderRepository.saveAndFlush(new DeckCommanderEntity(this.deck.getId(), this.bear.getId()));
	}

	@Test
	@DisplayName("Should create, list and revoke links with one-time token and hashed storage")
	void shouldCreateListAndRevokeShareLinks() throws Exception {
		this.mockMvc.perform(post("/decks/{id}/share-links", this.deck.getId())
				.contentType(MediaType.APPLICATION_JSON).content("{}"))
			.andExpect(status().isUnauthorized());

		this.mockMvc.perform(post("/decks/{id}/share-links", this.deck.getId())
				.header("Authorization", bearer(this.other))
				.contentType(MediaType.APPLICATION_JSON).content("{}"))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.error").value("DECK_NOT_FOUND"));

		final MvcResult created = this.mockMvc.perform(post("/decks/{id}/share-links", this.deck.getId())
				.header("Authorization", bearer(this.owner))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"expires_in_days\":7}"))
			.andExpect(status().isCreated())
			.andExpect(header().string("Cache-Control", "no-store"))
			.andExpect(jsonPath("$.id").isNumber())
			.andExpect(jsonPath("$.token").isString())
			.andExpect(jsonPath("$.url").isString())
			.andExpect(jsonPath("$.created_at").isNotEmpty())
			.andExpect(jsonPath("$.expires_at").isNotEmpty())
			.andReturn();
		final JsonNode body = this.objectMapper.readTree(created.getResponse().getContentAsString());
		final String token = body.get("token").asText();
		final long linkId = body.get("id").asLong();
		assertThat(body.get("url").asText()).endsWith("/shared/decks/" + token);

		final DeckShareLinkEntity stored = this.shareLinkRepository.findById(linkId).orElseThrow();
		assertThat(stored.getTokenHash()).isEqualTo(sha256(token));
		assertThat(stored.getTokenHash()).isNotEqualTo(token);
		assertThat(stored.getCreatedBy()).isEqualTo(this.owner.getId());
		assertThat(stored.getExpiresAt()).isAfter(LocalDateTime.now());

		this.mockMvc.perform(get("/decks/{id}/share-links", this.deck.getId())
				.header("Authorization", bearer(this.owner)))
			.andExpect(status().isOk())
			.andExpect(header().string("Cache-Control", "no-store"))
			.andExpect(jsonPath("$.links[0].id").value((int) linkId))
			.andExpect(jsonPath("$.links[0].active").value(true))
			.andExpect(jsonPath("$.links[0].revoked_at").doesNotExist())
			.andExpect(jsonPath("$.links[0].token").doesNotExist())
			.andExpect(jsonPath("$.links[0].url").doesNotExist());

		this.mockMvc.perform(delete("/decks/{id}/share-links/{linkId}", this.deck.getId(), linkId)
				.header("Authorization", bearer(this.owner)))
			.andExpect(status().isNoContent());
		this.mockMvc.perform(delete("/decks/{id}/share-links/{linkId}", this.deck.getId(), linkId)
				.header("Authorization", bearer(this.owner)))
			.andExpect(status().isNoContent());
		this.mockMvc.perform(delete("/decks/{id}/share-links/{linkId}", this.deck.getId(), 999_999L)
				.header("Authorization", bearer(this.owner)))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.error").value("SHARE_LINK_NOT_FOUND"));

		final DeckShareLinkEntity revoked = this.shareLinkRepository.findById(linkId).orElseThrow();
		assertThat(revoked.getRevokedAt()).isNotNull();
		assertThat(revoked.getRevokedBy()).isEqualTo(this.owner.getId());

		this.mockMvc.perform(get("/shared/decks/{token}", token))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.error").value("SHARE_LINK_NOT_FOUND"));

		this.mockMvc.perform(get("/decks/{id}/share-links", this.deck.getId())
				.header("Authorization", bearer(this.owner)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.links[0].active").value(false))
			.andExpect(jsonPath("$.links[0].revoked_at").isNotEmpty());
	}

	@Test
	@DisplayName("Should allow optional body, default TTL and reject invalid expiry values")
	void shouldValidateShareLinkExpiry() throws Exception {
		final MvcResult created = this.mockMvc.perform(post("/decks/{id}/share-links", this.deck.getId())
				.header("Authorization", bearer(this.owner))
				.contentType(MediaType.APPLICATION_JSON))
			.andExpect(status().isCreated())
			.andReturn();
		final JsonNode body = this.objectMapper.readTree(created.getResponse().getContentAsString());
		final long linkId = body.get("id").asLong();
		final DeckShareLinkEntity stored = this.shareLinkRepository.findById(linkId).orElseThrow();
		assertThat(stored.getExpiresAt()).isAfter(LocalDateTime.now().plusDays(29));

		this.mockMvc.perform(post("/decks/{id}/share-links", this.deck.getId())
				.header("Authorization", bearer(this.owner))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"expires_in_days\":0}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("INVALID_SHARE_LINK_DATA"));

		this.mockMvc.perform(post("/decks/{id}/share-links", this.deck.getId())
				.header("Authorization", bearer(this.owner))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"expires_in_days\":366}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("INVALID_SHARE_LINK_DATA"));
	}

	@Test
	@DisplayName("Should enforce owner, admin, public deck and hidden deck rules for link management")
	void shouldEnforceShareLinkPermissions() throws Exception {
		this.mockMvc.perform(post("/decks/{id}/share-links", this.deck.getId())
				.header("Authorization", bearer(this.admin))
				.contentType(MediaType.APPLICATION_JSON).content("{}"))
			.andExpect(status().isCreated());

		final DeckEntity publicDeck = saveDeck("Public Share Deck", this.owner, "published", false);
		addRow(publicDeck, this.bolt, 1, "main", "nonfoil", LocalDateTime.now());

		this.mockMvc.perform(post("/decks/{id}/share-links", publicDeck.getId())
				.header("Authorization", bearer(this.other))
				.contentType(MediaType.APPLICATION_JSON).content("{}"))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.error").value("FORBIDDEN"));
		this.mockMvc.perform(get("/decks/{id}/share-links", publicDeck.getId())
				.header("Authorization", bearer(this.other)))
			.andExpect(status().isForbidden());
		this.mockMvc.perform(delete("/decks/{id}/share-links/{linkId}", publicDeck.getId(), 1)
				.header("Authorization", bearer(this.other)))
			.andExpect(status().isForbidden());

		this.mockMvc.perform(get("/decks/{id}/share-links", this.deck.getId())
				.header("Authorization", bearer(this.other)))
			.andExpect(status().isNotFound());
	}

	@Test
	@DisplayName("Should read a sanitized live deck view anonymously while hiding private metadata")
	void shouldReadSharedDeckSanitized() throws Exception {
		final String token = createLink(this.deck, this.owner, this.objectMapper.writeValueAsString(
				java.util.Map.of("expires_in_days", 7)));

		this.mockMvc.perform(get("/shared/decks/{token}", token))
			.andExpect(status().isOk())
			.andExpect(header().string("Cache-Control", "no-store"))
			.andExpect(jsonPath("$.deck_name").value("Share Deck"))
			.andExpect(jsonPath("$.description").value("Shared description"))
			.andExpect(jsonPath("$.tournament").value("Local test"))
			.andExpect(jsonPath("$.format").value(this.format.getId().intValue()))
			.andExpect(jsonPath("$.format_name").value(this.format.getName()))
			.andExpect(jsonPath("$.owner_username").value(this.owner.getUsername()))
			.andExpect(jsonPath("$.cover_card_id").value(this.bolt.getId().intValue()))
			.andExpect(jsonPath("$.cover_art_crop_url").value(this.bolt.getArtCropUrl()))
			.andExpect(jsonPath("$.commander_card_ids[0]").value(this.bear.getId().intValue()))
			.andExpect(jsonPath("$.companion_card_id").value(this.companion.getId().intValue()))
			.andExpect(jsonPath("$.main_board.length()").value(3))
			.andExpect(jsonPath("$.side_board.length()").value(1))
			.andExpect(jsonPath("$.maybe_board.length()").value(1))
			.andExpect(jsonPath("$.main_board[0].finish").value("nonfoil"))
			.andExpect(jsonPath("$.main_board[1].finish").value("foil"))
			.andExpect(jsonPath("$.validation_status").isNotEmpty())
			.andExpect(jsonPath("$.issue_count").isNotEmpty())
			.andExpect(jsonPath("$.issues").isArray())
			.andExpect(jsonPath("$.user_id").doesNotExist())
			.andExpect(jsonPath("$.folder_id").doesNotExist())
			.andExpect(jsonPath("$.share_url").doesNotExist())
			.andExpect(jsonPath("$.version").doesNotExist())
			.andExpect(jsonPath("$.parent_deck_id").doesNotExist())
			.andExpect(jsonPath("$.is_private").doesNotExist())
			.andExpect(jsonPath("$.status").doesNotExist())
			.andExpect(jsonPath("$.review_note").doesNotExist())
			.andExpect(jsonPath("$.main_board[0].id").doesNotExist())
			.andExpect(jsonPath("$.main_board[0].deck_id").doesNotExist());

		this.deck.setName("Share Deck");
		this.deckRepository.saveAndFlush(this.deck);
		this.mockMvc.perform(put("/decks/{id}/cards/{cardId}", this.deck.getId(), this.bolt.getId())
				.param("section", "main")
				.param("finish", "nonfoil")
				.header("Authorization", bearer(this.owner))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"quantity\":3}"))
			.andExpect(status().isOk());
		this.mockMvc.perform(get("/shared/decks/{token}", token))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.main_board[?(@.card_id==" + this.bolt.getId()
					+ " && @.finish=='nonfoil')].quantity").value(
							org.hamcrest.Matchers.contains(3)));

		this.mockMvc.perform(put("/decks/{id}", this.deck.getId())
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"deck_name\":\"Token Write\",\"format\":" + this.format.getId() + "}"))
			.andExpect(status().isUnauthorized());
		assertThat(this.deckRepository.findById(this.deck.getId()).orElseThrow().getName()).isEqualTo("Share Deck");
	}

	@Test
	@DisplayName("Should return generic 404 for invalid, expired, revoked and malformed tokens")
	void shouldReturnGeneric404ForInvalidTokens() throws Exception {
		final String token = createLink(this.deck, this.owner, "{}");
		this.mockMvc.perform(get("/shared/decks/{token}", token + "x"))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.error").value("SHARE_LINK_NOT_FOUND"));

		final DeckShareLinkEntity expired = new DeckShareLinkEntity();
		expired.setDeckId(this.deck.getId());
		expired.setTokenHash(sha256("expired-token"));
		expired.setCreatedBy(this.owner.getId());
		expired.setCreatedAt(LocalDateTime.now().minusDays(2));
		expired.setExpiresAt(LocalDateTime.now().minusDays(1));
		this.shareLinkRepository.saveAndFlush(expired);
		this.mockMvc.perform(get("/shared/decks/{token}", "expired-token"))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.error").value("SHARE_LINK_NOT_FOUND"));

		this.mockMvc.perform(delete("/decks/{id}/share-links/{linkId}", this.deck.getId(),
				this.shareLinkRepository.findByDeckIdOrderByCreatedAtDescIdDesc(this.deck.getId()).getFirst().getId())
				.header("Authorization", bearer(this.owner)))
			.andExpect(status().isNoContent());
		this.mockMvc.perform(get("/shared/decks/{token}", token))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.error").value("SHARE_LINK_NOT_FOUND"));

		this.mockMvc.perform(get("/shared/decks/"))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.error").value("NOT_FOUND"));
	}

	@Test
	@DisplayName("Should share pending and published decks read-only")
	void shouldSharePendingAndPublishedDecks() throws Exception {
		final DeckEntity pending = saveDeck("Pending Share Deck", this.owner, "pending_review", true);
		pending.setSubmittedAt(LocalDateTime.now());
		this.deckRepository.saveAndFlush(pending);
		addRow(pending, this.bolt, 1, "main", "nonfoil", LocalDateTime.now());
		final String pendingToken = createLink(pending, this.owner, "{}");
		this.mockMvc.perform(get("/shared/decks/{token}", pendingToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.deck_name").value("Pending Share Deck"))
			.andExpect(jsonPath("$.status").doesNotExist());

		final DeckEntity published = saveDeck("Published Share Deck", this.owner, "published", false);
		this.deckRepository.saveAndFlush(published);
		addRow(published, this.bear, 1, "main", "nonfoil", LocalDateTime.now());
		final String publishedToken = createLink(published, this.owner, "{}");
		this.mockMvc.perform(get("/shared/decks/{token}", publishedToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.deck_name").value("Published Share Deck"));
	}

	@Test
	@DisplayName("Should copy a shared deck into an independent private draft and preserve source")
	void shouldCopySharedDeck() throws Exception {
		final int originalVersion = this.deckRepository.findById(this.deck.getId()).orElseThrow().getVersion().intValue();
		final String token = createLink(this.deck, this.owner, "{}");

		this.mockMvc.perform(post("/shared/decks/{token}/copy", token))
			.andExpect(status().isUnauthorized());

		this.mockMvc.perform(post("/shared/decks/{token}/copy", token)
				.header("Authorization", bearer(this.other)))
			.andExpect(status().isCreated())
			.andExpect(header().string("Cache-Control", "no-store"))
			.andExpect(jsonPath("$.id").isNumber())
			.andExpect(jsonPath("$.version").value(1))
			.andExpect(jsonPath("$.status").value("draft"))
			.andExpect(jsonPath("$.user_id").value(this.other.getId().intValue()))
			.andExpect(jsonPath("$.folder_id").doesNotExist())
			.andExpect(jsonPath("$.parent_deck_id").value(this.deck.getId().intValue()))
			.andExpect(jsonPath("$.deck_name").value("Copy of Share Deck"))
			.andExpect(jsonPath("$.format").value(this.format.getId().intValue()))
			.andExpect(jsonPath("$.description").value("Shared description"))
			.andExpect(jsonPath("$.tournament").value("Local test"))
			.andExpect(jsonPath("$.cover_card_id").value(this.bolt.getId().intValue()))
			.andExpect(jsonPath("$.companion_card_id").value(this.companion.getId().intValue()))
			.andExpect(jsonPath("$.commander_card_ids[0]").value(this.bear.getId().intValue()))
			.andExpect(jsonPath("$.deck_contents[*].quantity").value(org.hamcrest.Matchers.hasItems(1, 2, 3)));

		final DeckEntity source = this.deckRepository.findById(this.deck.getId()).orElseThrow();
		this.mockMvc.perform(post("/shared/decks/{token}/copy", token)
				.header("Authorization", bearer(this.admin))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"deck_name\":\"Admin Shared Copy\"}"))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.deck_name").value("Admin Shared Copy"));

		final String response = this.mockMvc.perform(post("/shared/decks/{token}/copy", token)
				.header("Authorization", bearer(this.other))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"deck_name\":\"Second Copy\"}"))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.deck_name").value("Second Copy"))
			.andReturn().getResponse().getContentAsString();
		final long copyId = this.objectMapper.readTree(response).get("id").asLong();
		final DeckEntity copy = this.deckRepository.findById(copyId).orElseThrow();
		assertThat(copy.getVersion()).isEqualTo(1L);
		assertThat(copy.getUserId()).isEqualTo(this.other.getId());
		assertThat(copy.getStatus()).isEqualTo("draft");
		assertThat(copy.getIsPrivate()).isTrue();
		assertThat(copy.getFolderId()).isNull();
		assertThat(copy.getCompanionCardId()).isEqualTo(this.companion.getId());
		assertThat(copy.isCoverManual()).isTrue();
		assertThat(copy.getCoverCardId()).isEqualTo(this.bolt.getId());
		assertThat(this.cardInDeckRepository.findByDeckId(copyId)).hasSize(5);
		assertThat(this.deckCommanderRepository.findByDeckId(copyId)).hasSize(1);

		assertThat(source.getVersion()).isEqualTo(originalVersion);
		assertThat(this.cardInDeckRepository.findByDeckId(this.deck.getId())).hasSize(5);

		this.mockMvc.perform(delete("/decks/{id}/share-links/{linkId}", this.deck.getId(),
				this.shareLinkRepository.findByDeckIdOrderByCreatedAtDescIdDesc(this.deck.getId()).getFirst().getId())
				.header("Authorization", bearer(this.owner)))
			.andExpect(status().isNoContent());
		this.mockMvc.perform(post("/shared/decks/{token}/copy", token)
				.header("Authorization", bearer(this.other)))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.error").value("SHARE_LINK_NOT_FOUND"));
	}

	private String createLink(DeckEntity target, UserEntity user, String body) throws Exception {
		final MvcResult result = this.mockMvc.perform(post("/decks/{id}/share-links", target.getId())
				.header("Authorization", bearer(user))
				.contentType(MediaType.APPLICATION_JSON)
				.content(body))
			.andExpect(status().isCreated())
			.andReturn();
		return this.objectMapper.readTree(result.getResponse().getContentAsString()).get("token").asText();
	}

	private String bearer(UserEntity user) {
		return "Bearer " + this.jwtService.issueAccessToken(User.builder()
			.id(user.getId())
			.username(user.getUsername())
			.role(user.getRole())
			.build());
	}

	private UserEntity saveUser(String username, String email, String role) {
		final UserEntity user = new UserEntity();
		user.setName(username);
		user.setUsername(username);
		user.setEmail(email);
		user.setCountry("USA");
		user.setHashedPassword("hashed-password");
		user.setRole(role);
		user.setIsActive(true);
		user.setEmailVerifiedAt(LocalDateTime.now());
		user.setCreatedAt(LocalDateTime.now());
		return this.userRepository.save(user);
	}

	private DeckEntity saveDeck(String name, UserEntity user, String status, boolean isPrivate) {
		final DeckEntity entity = new DeckEntity();
		entity.setName(name);
		entity.setUserId(user.getId());
		entity.setFormatId(this.format.getId());
		entity.setStatus(status);
		entity.setIsPrivate(isPrivate);
		if ("published".equals(status)) {
			entity.setPublishedAt(LocalDateTime.now());
		}
		return this.deckRepository.save(entity);
	}

	private CardEntity saveCard(String name, String typeLine, int cmc) {
		final CardEntity card = new CardEntity();
		card.setName(name);
		card.setOracleId(UUID.randomUUID());
		card.setScryfallId(UUID.randomUUID());
		card.setRarity("rare");
		card.setCmc(cmc);
		card.setCardType(typeLine);
		card.setTypeLine(typeLine);
		card.setCardText("");
		card.setImageUrl("https://example.test/" + name.replace(' ', '-') + ".jpg");
		card.setArtCropUrl("https://example.test/" + name.replace(' ', '-') + "-crop.jpg");
		card.setLanguage("en");
		card.setFoil(false);
		card.setPromo(false);
		card.setGameChanger(false);
		card.setIsBasicLand(false);
		card.setCollectorNumber("1");
		return this.cardRepository.save(card);
	}

	private CardInDeckEntity addRow(DeckEntity target, CardEntity card, int quantity, String section, String finish,
			LocalDateTime addedAt) {
		return this.cardInDeckRepository.saveAndFlush(CardInDeckEntity.builder()
			.deckId(target.getId())
			.cardId(card.getId())
			.quantity(quantity)
			.section(section)
			.finish(finish)
			.addedAt(addedAt)
			.build());
	}

	private static String sha256(String value) throws Exception {
		return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
			.digest(value.getBytes(StandardCharsets.UTF_8)));
	}
}
