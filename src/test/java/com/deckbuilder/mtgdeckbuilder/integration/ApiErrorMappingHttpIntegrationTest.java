package com.deckbuilder.mtgdeckbuilder.integration;

import com.deckbuilder.mtgdeckbuilder.infrastructure.CardInDeckRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CardRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.DeckCommanderRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.DeckRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.FormatRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.UserRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardInDeckEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckCommanderEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.FormatEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.UserEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.JwtService;
import com.deckbuilder.mtgdeckbuilder.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Transactional
@AutoConfigureMockMvc
class ApiErrorMappingHttpIntegrationTest extends PostgresIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private FormatRepository formatRepository;

	@Autowired
	private CardRepository cardRepository;

	@Autowired
	private DeckRepository deckRepository;

	@Autowired
	private CardInDeckRepository cardInDeckRepository;

	@Autowired
	private DeckCommanderRepository deckCommanderRepository;

	@Autowired
	private JwtService jwtService;

	private UserEntity owner;
	private UserEntity admin;
	private FormatEntity format;
	private CardEntity card;
	private DeckEntity deck;

	@BeforeEach
	void setUp() {
		final String suffix = UUID.randomUUID().toString().substring(0, 8);
		this.owner = saveUser("apierrorowner" + suffix, "apierrorowner" + suffix + "@example.test", "USER");
		this.admin = saveUser("apierroradmin" + suffix, "apierroradmin" + suffix + "@example.test", "ADMIN");
		this.format = this.formatRepository.saveAndFlush(FormatEntity.builder()
				.name("API Error Format " + suffix)
				.description("Test format")
				.minDeckSize(0)
				.tracksLegality(false)
				.build());
		this.card = saveCard("API Error Card " + suffix);
		this.deck = new DeckEntity();
		this.deck.setName("API Error Deck " + suffix);
		this.deck.setUserId(this.owner.getId());
		this.deck.setFormatId(this.format.getId());
		this.deck.setStatus("draft");
		this.deck.setIsPrivate(true);
		this.deck = this.deckRepository.saveAndFlush(this.deck);
		this.cardInDeckRepository.saveAndFlush(CardInDeckEntity.builder()
				.deckId(this.deck.getId())
				.cardId(this.card.getId())
				.quantity(1)
				.section("main")
				.finish("nonfoil")
				.addedAt(LocalDateTime.now())
				.build());
		this.deckCommanderRepository.saveAndFlush(new DeckCommanderEntity(this.deck.getId(), this.card.getId()));
	}

	@Test
	void missingRequiredParameterReturnsErrorResponse() throws Exception {
		this.mockMvc.perform(delete("/decks/1/cards/1").with(userJwt()))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.success").value(false))
				.andExpect(jsonPath("$.error").value("MISSING_REQUEST_PARAMETER"))
				.andExpect(jsonPath("$.message").isNotEmpty())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.path").value("/decks/1/cards/1"))
				.andExpect(jsonPath("$.timestamp").isNotEmpty());
	}

	@Test
	void unsupportedMethodReturnsErrorResponse() throws Exception {
		this.mockMvc.perform(post("/cards").with(userJwt()))
				.andExpect(status().isMethodNotAllowed())
				.andExpect(jsonPath("$.success").value(false))
				.andExpect(jsonPath("$.error").value("METHOD_NOT_ALLOWED"))
				.andExpect(jsonPath("$.status").value(405))
				.andExpect(jsonPath("$.path").value("/cards"))
				.andExpect(jsonPath("$.timestamp").isNotEmpty());
	}

	@Test
	void unsupportedMediaTypeReturnsErrorResponse() throws Exception {
		this.mockMvc.perform(post("/decks").with(userJwt())
						.contentType(MediaType.TEXT_PLAIN).content("not-json"))
				.andExpect(status().isUnsupportedMediaType())
				.andExpect(jsonPath("$.success").value(false))
				.andExpect(jsonPath("$.error").value("UNSUPPORTED_MEDIA_TYPE"))
				.andExpect(jsonPath("$.status").value(415))
				.andExpect(jsonPath("$.path").value("/decks"))
				.andExpect(jsonPath("$.timestamp").isNotEmpty());
	}

	@Test
	void missingDeckCardReturns404WithoutReplacingExistingContents() throws Exception {
		this.mockMvc.perform(put("/decks/{id}", this.deck.getId())
						.header("Authorization", bearer(this.owner))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"deck_name":"Updated","format":%d,
								 "deck_contents":[{"card_id":999999999,"quantity":1,"section":"main"}]}
								""".formatted(this.format.getId())))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.error").value("CARD_NOT_FOUND"))
				.andExpect(jsonPath("$.status").value(404));

		assertThat(this.cardInDeckRepository.findByDeckId(this.deck.getId()))
				.singleElement().extracting(CardInDeckEntity::getCardId).isEqualTo(this.card.getId());
	}

	@Test
	void missingCommanderCardReturns404WithoutReplacingExistingCommanders() throws Exception {
		this.mockMvc.perform(put("/decks/{id}", this.deck.getId())
						.header("Authorization", bearer(this.owner))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"deck_name":"Updated","format":%d,"commander_card_ids":[999999999]}
								""".formatted(this.format.getId())))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.error").value("CARD_NOT_FOUND"))
				.andExpect(jsonPath("$.status").value(404));

		assertThat(this.deckCommanderRepository.findByDeckId(this.deck.getId()))
				.singleElement().extracting(DeckCommanderEntity::getCardId).isEqualTo(this.card.getId());
	}

	@Test
	void missingRequiredQuantityReturnsStandard400Error() throws Exception {
		this.mockMvc.perform(delete("/decks/{id}/cards/{card_id}", this.deck.getId(), this.card.getId())
						.header("Authorization", bearer(this.owner)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.success").value(false))
				.andExpect(jsonPath("$.error").value("MISSING_REQUEST_PARAMETER"))
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.path").value("/decks/" + this.deck.getId() + "/cards/" + this.card.getId()))
				.andExpect(jsonPath("$.timestamp").isNotEmpty());
	}

	@Test
	void deletingMissingUserReturns404UserNotFound() throws Exception {
		this.mockMvc.perform(delete("/users/{id}", 999999999)
						.header("Authorization", bearer(this.admin)))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.error").value("USER_NOT_FOUND"))
				.andExpect(jsonPath("$.status").value(404));
	}

	@Test
	void deletingLastAdminReturns409AndKeepsAccount() throws Exception {
		this.mockMvc.perform(delete("/users/{id}", this.admin.getId())
						.header("Authorization", bearer(this.admin)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.error").value("LAST_ADMIN_CANNOT_BE_DELETED"))
				.andExpect(jsonPath("$.status").value(409));

		assertThat(this.userRepository.findById(this.admin.getId())).isPresent();
	}

	private UserEntity saveUser(String username, String email, String role) {
		final UserEntity user = new UserEntity();
		user.setName(username);
		user.setUsername(username);
		user.setEmail(email);
		user.setHashedPassword("hashed-password");
		user.setRole(role);
		user.setIsActive(true);
		user.setEmailVerifiedAt(LocalDateTime.now());
		return this.userRepository.saveAndFlush(user);
	}

	private CardEntity saveCard(String name) {
		final CardEntity card = new CardEntity();
		card.setName(name);
		card.setOracleId(UUID.randomUUID());
		card.setScryfallId(UUID.randomUUID());
		card.setManaCost("{1}");
		card.setCmc(1);
		card.setColorIdentity("");
		card.setRarity("rare");
		card.setCardType("Instant");
		card.setTypeLine("Instant");
		card.setCardText("");
		card.setImageUrl("https://example.test/card.jpg");
		card.setLanguage("en");
		card.setFoil(false);
		card.setPromo(false);
		card.setGameChanger(false);
		card.setIsBasicLand(false);
		card.setCollectorNumber("1");
		return this.cardRepository.saveAndFlush(card);
	}

	private String bearer(UserEntity user) {
		return "Bearer " + this.jwtService.issueAccessToken(User.builder()
				.id(user.getId()).username(user.getUsername()).role(user.getRole()).build());
	}

	private static org.springframework.test.web.servlet.request.RequestPostProcessor userJwt() {
		return jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"));
	}
}
