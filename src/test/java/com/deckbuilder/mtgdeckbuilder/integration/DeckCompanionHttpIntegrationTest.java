package com.deckbuilder.mtgdeckbuilder.integration;

import com.deckbuilder.mtgdeckbuilder.application.DeckFolderService;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CardInDeckRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CardRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.DeckRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.FormatRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.UserRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardInDeckEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.FormatEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.UserEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.JwtService;
import com.deckbuilder.mtgdeckbuilder.model.User;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("Deck companion HTTP integration tests")
@Transactional
@AutoConfigureMockMvc
class DeckCompanionHttpIntegrationTest extends PostgresIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private DeckRepository deckRepository;

	@Autowired
	private CardRepository cardRepository;

	@Autowired
	private CardInDeckRepository cardInDeckRepository;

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
	private CardEntity deckCard;
	private CardEntity companion;
	private CardEntity otherCompanion;
	private CardEntity nonCompanion;
	private DeckEntity deck;
	private Long folderId;

	@BeforeEach
	void setUp() {
		this.owner = saveUser("companionowner", "companionowner@example.com", "USER");
		this.other = saveUser("companionother", "companionother@example.com", "USER");
		this.admin = saveUser("companionadmin", "companionadmin@example.com", "ADMIN");
		this.format = this.formatRepository.save(FormatEntity.builder()
			.name("Companion HTTP Format")
			.description("No legality or size rules")
			.minDeckSize(0)
			.tracksLegality(false)
			.build());
		this.deckCard = saveCard("Lightning Bolt", "Instant", 1);
		this.companion = saveCard("Lurrus of the Dream-Den", "Creature", 2);
		this.otherCompanion = saveCard("Obosh, the Preypiercer", "Creature", 3);
		this.nonCompanion = saveCard("Grizzly Bears", "Creature", 2);
		this.folderId = this.deckFolderService.create(this.owner.getId(), "Companion Folder", null).getId();
		this.deck = saveDeck("Companion Deck", this.owner, "draft", true);
		this.deck.setFolderId(this.folderId);
		this.deckRepository.saveAndFlush(this.deck);
		this.cardInDeckRepository.saveAndFlush(CardInDeckEntity.builder()
			.deckId(this.deck.getId())
			.cardId(this.deckCard.getId())
			.quantity(1)
			.section("main")
			.addedAt(LocalDateTime.now())
			.build());
	}

	@Test
	@DisplayName("Should expose, set, change and clear the companion while preserving cover and folder")
	void shouldSetChangeAndClearCompanion() throws Exception {
		this.mockMvc.perform(get("/decks/{id}", this.deck.getId())
				.header("Authorization", bearer(this.owner)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.companion_card_id").doesNotExist());

		this.mockMvc.perform(put("/decks/{id}/cover", this.deck.getId())
				.header("Authorization", bearer(this.owner))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"card_id\":" + this.deckCard.getId() + "}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.cover_card_id").value(this.deckCard.getId().intValue()));

		this.mockMvc.perform(put("/decks/{id}/companion", this.deck.getId())
				.header("Authorization", bearer(this.owner))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"card_id\":" + this.companion.getId() + "}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.companion_card_id").value(this.companion.getId().intValue()))
			.andExpect(jsonPath("$.cover_card_id").value(this.deckCard.getId().intValue()))
			.andExpect(jsonPath("$.folder_id").value(this.folderId.intValue()));

		this.mockMvc.perform(get("/decks/{id}", this.deck.getId())
				.header("Authorization", bearer(this.owner)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.companion_card_id").value(this.companion.getId().intValue()))
			.andExpect(jsonPath("$.cover_card_id").value(this.deckCard.getId().intValue()))
			.andExpect(jsonPath("$.folder_id").value(this.folderId.intValue()));

		this.mockMvc.perform(put("/decks/{id}/companion", this.deck.getId())
				.header("Authorization", bearer(this.owner))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"card_id\":" + this.otherCompanion.getId() + "}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.companion_card_id").value(this.otherCompanion.getId().intValue()));
		assertThat(this.deckRepository.findById(this.deck.getId()).orElseThrow().getCompanionCardId())
			.isEqualTo(this.otherCompanion.getId());

		this.mockMvc.perform(put("/decks/{id}/companion", this.deck.getId())
				.header("Authorization", bearer(this.owner))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"card_id\":null}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.companion_card_id").doesNotExist());
		assertThat(this.deckRepository.findById(this.deck.getId()).orElseThrow().getCompanionCardId()).isNull();
	}

	@Test
	@DisplayName("Should reject a missing companion card without writing")
	void shouldRejectMissingCompanionCard() throws Exception {
		this.deck.setCompanionCardId(this.companion.getId());
		this.deckRepository.saveAndFlush(this.deck);

		this.mockMvc.perform(put("/decks/{id}/companion", this.deck.getId())
				.header("Authorization", bearer(this.owner))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"card_id\":999999}"))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.error").value("CARD_NOT_FOUND"));

		assertThat(this.deckRepository.findById(this.deck.getId()).orElseThrow().getCompanionCardId())
			.isEqualTo(this.companion.getId());
	}

	@Test
	@DisplayName("Should enforce owner, admin, visitor, hidden and public foreign deck permissions")
	void shouldEnforceCompanionPermissions() throws Exception {
		this.mockMvc.perform(put("/decks/{id}/companion", this.deck.getId())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"card_id\":" + this.companion.getId() + "}"))
			.andExpect(status().isUnauthorized());

		this.mockMvc.perform(put("/decks/{id}/companion", this.deck.getId())
				.header("Authorization", bearer(this.other))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"card_id\":" + this.companion.getId() + "}"))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.error").value("DECK_NOT_FOUND"));

		final DeckEntity published = saveDeck("Public Companion Deck", this.owner, "published", false);
		this.mockMvc.perform(put("/decks/{id}/companion", published.getId())
				.header("Authorization", bearer(this.other))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"card_id\":" + this.companion.getId() + "}"))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.error").value("FORBIDDEN"));

		this.mockMvc.perform(put("/decks/{id}/companion", this.deck.getId())
				.header("Authorization", bearer(this.admin))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"card_id\":" + this.companion.getId() + "}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.companion_card_id").value(this.companion.getId().intValue()));
	}

	@Test
	@DisplayName("Should reject changing the companion of a published deck without writing")
	void shouldRejectPublishedDeckCompanionChange() throws Exception {
		final DeckEntity published = saveDeck("Published Companion Deck", this.owner, "published", false);
		published.setCompanionCardId(this.companion.getId());
		this.deckRepository.saveAndFlush(published);

		this.mockMvc.perform(put("/decks/{id}/companion", published.getId())
				.header("Authorization", bearer(this.owner))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"card_id\":" + this.otherCompanion.getId() + "}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("INVALID_DECK_COMPOSITION"));

		assertThat(this.deckRepository.findById(published.getId()).orElseThrow().getCompanionCardId())
			.isEqualTo(this.companion.getId());
	}

	@Test
	@DisplayName("Should return a pending deck to draft and clear review state when companion changes")
	void shouldResetPendingReviewAndPreserveCoverFolder() throws Exception {
		final DeckEntity pending = saveDeck("Pending Companion Deck", this.owner, "pending_review", true);
		pending.setSubmittedAt(LocalDateTime.now());
		pending.setReviewedAt(LocalDateTime.now());
		pending.setReviewedBy(77L);
		pending.setReviewNote("Old note");
		pending.setCoverCardId(this.deckCard.getId());
		pending.setCoverManual(true);
		pending.setFolderId(this.folderId);
		this.deckRepository.saveAndFlush(pending);
		this.cardInDeckRepository.saveAndFlush(CardInDeckEntity.builder()
			.deckId(pending.getId())
			.cardId(this.deckCard.getId())
			.quantity(1)
			.section("main")
			.addedAt(LocalDateTime.now())
			.build());

		this.mockMvc.perform(put("/decks/{id}/companion", pending.getId())
				.header("Authorization", bearer(this.owner))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"card_id\":" + this.companion.getId() + "}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("draft"))
			.andExpect(jsonPath("$.submitted_at").doesNotExist())
			.andExpect(jsonPath("$.review_note").doesNotExist())
			.andExpect(jsonPath("$.companion_card_id").value(this.companion.getId().intValue()))
			.andExpect(jsonPath("$.cover_card_id").value(this.deckCard.getId().intValue()))
			.andExpect(jsonPath("$.folder_id").value(this.folderId.intValue()));

		final DeckEntity stored = this.deckRepository.findById(pending.getId()).orElseThrow();
		assertThat(stored.getStatus()).isEqualTo("draft");
		assertThat(stored.getSubmittedAt()).isNull();
		assertThat(stored.getReviewedAt()).isNull();
		assertThat(stored.getReviewedBy()).isNull();
		assertThat(stored.getReviewNote()).isNull();
		assertThat(stored.getCompanionCardId()).isEqualTo(this.companion.getId());
		assertThat(stored.getCoverCardId()).isEqualTo(this.deckCard.getId());
		assertThat(stored.isCoverManual()).isTrue();
		assertThat(stored.getFolderId()).isEqualTo(this.folderId);
	}

	@Test
	@DisplayName("Should preserve companion on deck update and copy it when duplicating")
	void shouldPreserveCompanionOnUpdateAndCopyOnDuplicate() throws Exception {
		this.deck.setCompanionCardId(this.companion.getId());
		this.deckRepository.saveAndFlush(this.deck);

		this.mockMvc.perform(put("/decks/{id}", this.deck.getId())
				.header("Authorization", bearer(this.owner))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"deck_name\":\"Renamed Deck\",\"format\":" + this.format.getId()
						+ ",\"description\":\"Edited\",\"companion_card_id\":" + this.otherCompanion.getId() + "}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.deck_name").value("Renamed Deck"))
			.andExpect(jsonPath("$.companion_card_id").value(this.companion.getId().intValue()));
		assertThat(this.deckRepository.findById(this.deck.getId()).orElseThrow().getCompanionCardId())
			.isEqualTo(this.companion.getId());

		final String response = this.mockMvc.perform(post("/decks/{id}/duplicate", this.deck.getId())
				.header("Authorization", bearer(this.owner))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{}"))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.companion_card_id").value(this.companion.getId().intValue()))
			.andReturn().getResponse().getContentAsString();
		final Integer copyId = JsonPath.read(response, "$.id");
		assertThat(this.deckRepository.findById(copyId.longValue()).orElseThrow().getCompanionCardId())
			.isEqualTo(this.companion.getId());
		this.mockMvc.perform(get("/decks/{id}", copyId)
				.header("Authorization", bearer(this.owner)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.companion_card_id").value(this.companion.getId().intValue()));
	}

	@Test
	@DisplayName("Should expose companion validation issues without blocking reads")
	void shouldExposeCompanionValidationIssues() throws Exception {
		this.deck.setCompanionCardId(this.nonCompanion.getId());
		this.deckRepository.saveAndFlush(this.deck);

		this.mockMvc.perform(get("/decks/{id}/validation", this.deck.getId())
				.header("Authorization", bearer(this.owner)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.issues[*].code", hasItem("COMPANION_RULE_VIOLATION")));

		this.deck.setCompanionCardId(this.companion.getId());
		this.deckRepository.saveAndFlush(this.deck);

		this.mockMvc.perform(get("/decks/{id}/validation", this.deck.getId())
				.header("Authorization", bearer(this.owner)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.validation_status").value("legal"));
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

	private CardEntity saveCard(String name, String cardType, int cmc) {
		final CardEntity card = new CardEntity();
		card.setName(name);
		card.setOracleId(UUID.randomUUID());
		card.setScryfallId(UUID.randomUUID());
		card.setManaCost("{1}");
		card.setCmc(cmc);
		card.setColorIdentity("");
		card.setRarity("rare");
		card.setCardType(cardType);
		card.setTypeLine(cardType);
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
}
