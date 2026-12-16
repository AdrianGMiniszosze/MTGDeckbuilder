package com.deckbuilder.mtgdeckbuilder.integration;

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

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("Deck review and notification HTTP integration tests")
@Transactional
@AutoConfigureMockMvc
class DeckReviewHttpIntegrationTest extends PostgresIntegrationTest {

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
	private JwtService jwtService;

	private UserEntity owner;
	private UserEntity admin;
	private UserEntity other;
	private DeckEntity deck;

	@BeforeEach
	void setUp() {
		this.owner = saveUser("owner", "owner@example.com", "USER");
		this.admin = saveUser("admin", "admin@example.com", "ADMIN");
		this.other = saveUser("other", "other@example.com", "USER");
		final FormatEntity casual = this.formatRepository.save(FormatEntity.builder()
			.name("Review Casual")
			.description("No rules")
			.minDeckSize(0)
			.tracksLegality(false)
			.build());
		this.deck = new DeckEntity();
		this.deck.setName("Review deck");
		this.deck.setUserId(this.owner.getId());
		this.deck.setFormatId(casual.getId());
		this.deck.setIsPrivate(true);
		this.deck.setStatus("draft");
		this.deck = this.deckRepository.save(this.deck);

		CardEntity card = new CardEntity();
		card.setName("Test card");
		card.setOracleId(java.util.UUID.randomUUID());
		card.setScryfallId(java.util.UUID.randomUUID());
		card.setRarity("rare");
		card.setCmc(1);
		card.setCardType("Creature");
		card.setTypeLine("Creature");
		card.setCardText("");
		card.setImageUrl("https://example.test/card.jpg");
		card.setLanguage("en");
		card.setFoil(false);
		card.setPromo(false);
		card.setGameChanger(false);
		card = this.cardRepository.save(card);
		this.cardInDeckRepository.save(CardInDeckEntity.builder()
			.deckId(this.deck.getId())
			.cardId(card.getId())
			.quantity(4)
			.section("main")
			.build());
	}

	@Test
	@DisplayName("Should submit, approve and notify the owner")
	void shouldSubmitApproveAndNotify() throws Exception {
		this.mockMvc.perform(post("/decks/{id}/submit", this.deck.getId())
				.header("Authorization", bearer(this.owner)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("pending_review"))
			.andExpect(jsonPath("$.submitted_at").isNotEmpty());

		this.mockMvc.perform(post("/decks/{id}/review", this.deck.getId())
				.header("Authorization", bearer(this.admin))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"decision\":\"approve\",\"note\":\"Nice\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("published"))
			.andExpect(jsonPath("$.review_note").value("Nice"));

		this.mockMvc.perform(get("/decks/{id}", this.deck.getId()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("published"))
			.andExpect(jsonPath("$.review_note").doesNotExist());

		this.mockMvc.perform(get("/decks/{id}", this.deck.getId())
				.header("Authorization", bearer(this.owner)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.review_note").value("Nice"));

		this.mockMvc.perform(get("/notifications")
				.header("Authorization", bearer(this.owner)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$", hasSize(1)))
			.andExpect(jsonPath("$[0].type").value("deck_approved"))
			.andExpect(jsonPath("$[0].deck_name").value("Review deck"))
			.andExpect(jsonPath("$[0].read_at").doesNotExist());
	}

	@Test
	@DisplayName("Should reject with a note and return the deck to draft")
	void shouldRejectWithNote() throws Exception {
		this.mockMvc.perform(post("/decks/{id}/submit", this.deck.getId())
				.header("Authorization", bearer(this.owner)))
			.andExpect(status().isOk());

		this.mockMvc.perform(post("/decks/{id}/review", this.deck.getId())
				.header("Authorization", bearer(this.admin))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"decision\":\"reject\",\"note\":\"Fix the mana base\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("draft"))
			.andExpect(jsonPath("$.review_note").value("Fix the mana base"));

		this.mockMvc.perform(get("/notifications")
				.header("Authorization", bearer(this.owner)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[0].type").value("deck_rejected"))
			.andExpect(jsonPath("$[0].note").value("Fix the mana base"));
	}

	@Test
	@DisplayName("Should forbid a non-admin review and a self review")
	void shouldForbidInvalidReviewers() throws Exception {
		this.mockMvc.perform(post("/decks/{id}/submit", this.deck.getId())
				.header("Authorization", bearer(this.owner)))
			.andExpect(status().isOk());

		this.mockMvc.perform(post("/decks/{id}/review", this.deck.getId())
				.header("Authorization", bearer(this.other))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"decision\":\"approve\"}"))
			.andExpect(status().isForbidden());

		this.deck.setUserId(this.admin.getId());
		this.deckRepository.save(this.deck);
		this.mockMvc.perform(post("/decks/{id}/review", this.deck.getId())
				.header("Authorization", bearer(this.admin))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"decision\":\"approve\"}"))
			.andExpect(status().isForbidden());
	}

	@Test
	@DisplayName("Should mark all notifications read for the caller idempotently")
	void shouldMarkAllNotificationsRead() throws Exception {
		this.mockMvc.perform(post("/decks/{id}/submit", this.deck.getId())
				.header("Authorization", bearer(this.owner))).andExpect(status().isOk());
		this.mockMvc.perform(post("/decks/{id}/review", this.deck.getId())
				.header("Authorization", bearer(this.admin))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"decision\":\"reject\",\"note\":\"Fix\"}")).andExpect(status().isOk());
		this.mockMvc.perform(post("/decks/{id}/submit", this.deck.getId())
				.header("Authorization", bearer(this.owner))).andExpect(status().isOk());
		this.mockMvc.perform(post("/decks/{id}/review", this.deck.getId())
				.header("Authorization", bearer(this.admin))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"decision\":\"approve\"}")).andExpect(status().isOk());

		this.mockMvc.perform(post("/notifications/read-all")
				.header("Authorization", bearer(this.other)))
			.andExpect(status().isNoContent());
		this.mockMvc.perform(get("/notifications")
				.header("Authorization", bearer(this.owner)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$", hasSize(2)))
			.andExpect(jsonPath("$[0].read_at").doesNotExist())
			.andExpect(jsonPath("$[1].read_at").doesNotExist());

		this.mockMvc.perform(post("/notifications/read-all")
				.header("Authorization", bearer(this.owner)))
			.andExpect(status().isNoContent());
		this.mockMvc.perform(post("/notifications/read-all")
				.header("Authorization", bearer(this.owner)))
			.andExpect(status().isNoContent());
		this.mockMvc.perform(get("/notifications")
				.header("Authorization", bearer(this.owner)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[0].read_at").isNotEmpty())
			.andExpect(jsonPath("$[1].read_at").isNotEmpty());
	}

	@Test
	@DisplayName("Should list pending review decks for an admin")
	void shouldListPendingReviewDecksForAdmin() throws Exception {
		this.mockMvc.perform(post("/decks/{id}/submit", this.deck.getId())
				.header("Authorization", bearer(this.owner))).andExpect(status().isOk());

		this.mockMvc.perform(get("/decks")
				.param("status", "pending_review")
				.header("Authorization", bearer(this.admin)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.total_count").value(1))
			.andExpect(jsonPath("$.decks[0].id").value(this.deck.getId().intValue()))
			.andExpect(jsonPath("$.decks[0].status").value("pending_review"));
	}

	@Test
	@DisplayName("Should mark notifications read only for their owner")
	void shouldMarkReadForOwnerOnly() throws Exception {
		this.mockMvc.perform(post("/decks/{id}/submit", this.deck.getId())
				.header("Authorization", bearer(this.owner))).andExpect(status().isOk());
		this.mockMvc.perform(post("/decks/{id}/review", this.deck.getId())
				.header("Authorization", bearer(this.admin))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"decision\":\"approve\"}")).andExpect(status().isOk());

		final String body = this.mockMvc.perform(get("/notifications")
				.header("Authorization", bearer(this.owner)))
			.andReturn().getResponse().getContentAsString();
		final int id = com.jayway.jsonpath.JsonPath.read(body, "$[0].id");

		this.mockMvc.perform(post("/notifications/{id}/read", id)
				.header("Authorization", bearer(this.other)))
			.andExpect(status().isNoContent());
		this.mockMvc.perform(get("/notifications")
				.header("Authorization", bearer(this.owner)))
			.andExpect(jsonPath("$[0].read_at").doesNotExist());

		this.mockMvc.perform(post("/notifications/{id}/read", id)
				.header("Authorization", bearer(this.owner)))
			.andExpect(status().isNoContent());
		this.mockMvc.perform(get("/notifications")
				.header("Authorization", bearer(this.owner)))
			.andExpect(jsonPath("$[0].read_at").isNotEmpty());

		this.mockMvc.perform(get("/notifications")
				.header("Authorization", bearer(this.other)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$", hasSize(0)));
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
}
