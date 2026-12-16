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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("Deck cover HTTP integration tests")
@Transactional
@AutoConfigureMockMvc
class DeckCoverHttpIntegrationTest extends PostgresIntegrationTest {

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
	private FormatEntity format;
	private CardEntity land;
	private CardEntity oldCard;
	private CardEntity newCard;
	private CardEntity outsideCard;
	private DeckEntity deck;

	@BeforeEach
	void setUp() {
		this.owner = saveUser("coverowner", "coverowner@example.com");
		this.other = saveUser("coverother", "coverother@example.com");
		this.format = this.formatRepository.save(FormatEntity.builder()
			.name("Cover Format")
			.description("No rules")
			.minDeckSize(0)
			.tracksLegality(false)
			.build());
		this.land = saveCard("Cover Land", "Basic Land — Forest", false);
		this.oldCard = saveCard("Old Cover", "Creature", false);
		this.newCard = saveCard("New Cover", "Creature", false);
		this.outsideCard = saveCard("Outside Cover", "Creature", false);
		this.deck = saveDeck("Cover Deck", this.owner, "draft", true);
		final LocalDateTime base = LocalDateTime.of(2025, 1, 1, 0, 0);
		this.cardInDeckRepository.saveAndFlush(CardInDeckEntity.builder()
			.deckId(this.deck.getId()).cardId(this.land.getId()).quantity(1).section("main")
			.addedAt(base).build());
		this.cardInDeckRepository.saveAndFlush(CardInDeckEntity.builder()
			.deckId(this.deck.getId()).cardId(this.oldCard.getId()).quantity(1).section("main")
			.addedAt(base.plusMinutes(1)).build());
		this.cardInDeckRepository.saveAndFlush(CardInDeckEntity.builder()
			.deckId(this.deck.getId()).cardId(this.newCard.getId()).quantity(1).section("main")
			.addedAt(base.plusMinutes(2)).build());
	}

	@Test
	@DisplayName("Should set a manual cover and restore the derived cover with null")
	void shouldSetAndClearCover() throws Exception {
		this.mockMvc.perform(put("/decks/{id}/cover", this.deck.getId())
				.header("Authorization", bearer(this.owner))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"card_id\":" + this.oldCard.getId() + "}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.cover_card_id").value(this.oldCard.getId().intValue()))
			.andExpect(jsonPath("$.cover_art_crop_url").value(this.oldCard.getArtCropUrl()));

		this.mockMvc.perform(put("/decks/{id}/cover", this.deck.getId())
				.header("Authorization", bearer(this.owner))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"card_id\":null}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.cover_card_id").value(this.newCard.getId().intValue()))
			.andExpect(jsonPath("$.cover_art_crop_url").value(this.newCard.getArtCropUrl()));
	}

	@Test
	@DisplayName("Should keep a manual cover when the deck contents change")
	void shouldKeepManualCoverOnEdit() throws Exception {
		this.mockMvc.perform(put("/decks/{id}/cover", this.deck.getId())
				.header("Authorization", bearer(this.owner))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"card_id\":" + this.oldCard.getId() + "}"))
			.andExpect(status().isOk());

		this.mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
				.post("/decks/{id}/cards", this.deck.getId())
				.header("Authorization", bearer(this.owner))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"card_id\":" + this.outsideCard.getId() + ",\"quantity\":1}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.cover_card_id").value(this.oldCard.getId().intValue()));
	}

	@Test
	@DisplayName("Should reject a cover card outside the deck and foreign decks")
	void shouldRejectInvalidCoverRequests() throws Exception {
		this.mockMvc.perform(put("/decks/{id}/cover", this.deck.getId())
				.header("Authorization", bearer(this.owner))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"card_id\":" + this.outsideCard.getId() + "}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("INVALID_DECK_COMPOSITION"));

		this.mockMvc.perform(put("/decks/{id}/cover", this.deck.getId())
				.header("Authorization", bearer(this.other))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"card_id\":" + this.oldCard.getId() + "}"))
			.andExpect(status().isNotFound());
	}

	@Test
	@DisplayName("Should reject changing the cover of a published deck")
	void shouldRejectPublishedDeckCoverChange() throws Exception {
		final DeckEntity published = saveDeck("Published Cover Deck", this.owner, "published", false);
		this.cardInDeckRepository.saveAndFlush(CardInDeckEntity.builder()
			.deckId(published.getId()).cardId(this.oldCard.getId()).quantity(1).section("main").build());

		this.mockMvc.perform(put("/decks/{id}/cover", published.getId())
				.header("Authorization", bearer(this.owner))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"card_id\":" + this.oldCard.getId() + "}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("INVALID_DECK_COMPOSITION"));
	}

	@Test
	@DisplayName("Should return a pending deck to draft when its cover changes")
	void shouldResetPendingReviewWhenCoverChanges() throws Exception {
		final DeckEntity pending = saveDeck("Pending Cover Deck", this.owner, "pending_review", true);
		pending.setSubmittedAt(LocalDateTime.now());
		pending.setReviewNote("Old note");
		this.deckRepository.saveAndFlush(pending);
		this.cardInDeckRepository.saveAndFlush(CardInDeckEntity.builder()
			.deckId(pending.getId()).cardId(this.oldCard.getId()).quantity(1).section("main").build());

		this.mockMvc.perform(put("/decks/{id}/cover", pending.getId())
				.header("Authorization", bearer(this.owner))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"card_id\":" + this.oldCard.getId() + "}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("draft"))
			.andExpect(jsonPath("$.submitted_at").doesNotExist())
			.andExpect(jsonPath("$.review_note").doesNotExist())
			.andExpect(jsonPath("$.cover_card_id").value(this.oldCard.getId().intValue()));

		final DeckEntity stored = this.deckRepository.findById(pending.getId()).orElseThrow();
		org.assertj.core.api.Assertions.assertThat(stored.getSubmittedAt()).isNull();
	}

	@Test
	@DisplayName("Should keep pending review status when moving a deck to a folder")
	void shouldKeepStatusWhenMovingFolder() throws Exception {
		final DeckEntity pending = saveDeck("Pending Folder Deck", this.owner, "pending_review", true);
		pending.setSubmittedAt(LocalDateTime.now());
		this.deckRepository.saveAndFlush(pending);
		final Long folderId = this.deckFolderService.create(this.owner.getId(), "Trading", null).getId();

		this.mockMvc.perform(put("/decks/{id}/folder", pending.getId())
				.header("Authorization", bearer(this.owner))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"folder_id\":" + folderId + "}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("pending_review"))
			.andExpect(jsonPath("$.submitted_at").isNotEmpty())
			.andExpect(jsonPath("$.folder_id").value(folderId.intValue()));

		final DeckEntity stored = this.deckRepository.findById(pending.getId()).orElseThrow();
		org.assertj.core.api.Assertions.assertThat(stored.getSubmittedAt()).isNotNull();
		org.assertj.core.api.Assertions.assertThat(stored.getStatus()).isEqualTo("pending_review");
	}

	private String bearer(UserEntity user) {
		return "Bearer " + this.jwtService.issueAccessToken(User.builder()
			.id(user.getId())
			.username(user.getUsername())
			.role(user.getRole())
			.build());
	}

	private UserEntity saveUser(String username, String email) {
		final UserEntity user = new UserEntity();
		user.setName(username);
		user.setUsername(username);
		user.setEmail(email);
		user.setCountry("USA");
		user.setHashedPassword("hashed-password");
		user.setRole("USER");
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

	private CardEntity saveCard(String name, String typeLine, boolean basicLand) {
		final CardEntity card = new CardEntity();
		card.setName(name);
		card.setOracleId(UUID.randomUUID());
		card.setScryfallId(UUID.randomUUID());
		card.setRarity("rare");
		card.setCmc(1);
		card.setCardType(typeLine.startsWith("Basic Land") ? "Land" : "Creature");
		card.setTypeLine(typeLine);
		card.setCardText("");
		card.setImageUrl("https://example.test/" + name.replace(' ', '-') + ".jpg");
		card.setArtCropUrl("https://example.test/" + name.replace(' ', '-') + "-crop.jpg");
		card.setLanguage("en");
		card.setFoil(false);
		card.setPromo(false);
		card.setGameChanger(false);
		card.setIsBasicLand(basicLand);
		card.setCollectorNumber("1");
		return this.cardRepository.save(card);
	}
}
