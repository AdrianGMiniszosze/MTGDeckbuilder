package com.deckbuilder.mtgdeckbuilder.integration;

import com.deckbuilder.mtgdeckbuilder.application.implement.PasswordHasher;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CardRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CollectionEntryRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.SetRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.UserRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CollectionEntryEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.SetEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.UserEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.JwtService;
import com.deckbuilder.mtgdeckbuilder.model.User;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("Collection Integration Tests")
@Transactional
@AutoConfigureMockMvc
class CollectionIntegrationTest extends PostgresIntegrationTest {

	private static final String PASSWORD = "secret-password";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private SetRepository setRepository;

	@Autowired
	private CardRepository cardRepository;

	@Autowired
	private CollectionEntryRepository collectionEntryRepository;

	@Autowired
	private PasswordHasher passwordHasher;

	@Autowired
	private JwtService jwtService;

	@Autowired
	private ObjectMapper objectMapper;

	private UserEntity owner;
	private UserEntity other;
	private SetEntity set;
	private CardEntity bolt;
	private CardEntity counterspell;
	private String ownerToken;
	private String otherToken;

	@BeforeEach
	void setUp() {
		this.owner = saveUser("owner", "owner@example.com");
		this.other = saveUser("other", "other@example.com");
		this.set = new SetEntity();
		this.set.setName("Dominaria United");
		this.set.setCode("DMU");
		this.set = this.setRepository.save(this.set);
		this.bolt = createCard("Lightning Bolt", "rare", this.set);
		this.counterspell = createCard("Counterspell", "common", this.set);
		this.ownerToken = bearer(this.owner);
		this.otherToken = bearer(this.other);
	}

	@Test
	@DisplayName("Should require a bearer token")
	void shouldRequireAuthentication() throws Exception {
		this.mockMvc.perform(get("/collection")).andExpect(status().isUnauthorized());
	}

	@Test
	@DisplayName("Should create a row and merge the same identity")
	void shouldCreateThenMerge() throws Exception {
		this.mockMvc
			.perform(post("/collection").header("Authorization", this.ownerToken)
				.contentType(MediaType.APPLICATION_JSON).content(addBody(this.bolt.getId(), 2, null, null, null)))
			.andExpect(status().isCreated())
			.andExpect(header().string("Cache-Control", "no-store"))
			.andExpect(jsonPath("$.card_id").value(this.bolt.getId().intValue()))
			.andExpect(jsonPath("$.card_name").value("Lightning Bolt"))
			.andExpect(jsonPath("$.rarity").value("rare"))
			.andExpect(jsonPath("$.finish").value("nonfoil"))
			.andExpect(jsonPath("$.condition").value("near_mint"))
			.andExpect(jsonPath("$.language").value("en"))
			.andExpect(jsonPath("$.quantity").value(2));

		this.mockMvc
			.perform(post("/collection").header("Authorization", this.ownerToken)
				.contentType(MediaType.APPLICATION_JSON).content(addBody(this.bolt.getId(), 3, null, null, null)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.quantity").value(5));

		assertThat(this.collectionEntryRepository.count()).isEqualTo(1);
		final CollectionEntryEntity stored = this.collectionEntryRepository.findAll().getFirst();
		assertThat(stored.getQuantity()).isEqualTo(5);
		assertThat(stored.getFinish()).isEqualTo("nonfoil");
	}

	@Test
	@DisplayName("Should keep different finishes as separate rows")
	void shouldSeparateFinishes() throws Exception {
		add(this.ownerToken, this.bolt.getId(), 2, "nonfoil", null, null).andExpect(status().isCreated());
		add(this.ownerToken, this.bolt.getId(), 3, "foil", null, null).andExpect(status().isCreated());

		this.mockMvc.perform(get("/collection").header("Authorization", this.ownerToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.collection", hasSize(2)))
			.andExpect(jsonPath("$.total_entries").value(2))
			.andExpect(jsonPath("$.total_cards").value(5));
	}

	@Test
	@DisplayName("Should filter, sort and paginate without leaking another user")
	void shouldFilterSortAndPaginate() throws Exception {
		add(this.ownerToken, this.bolt.getId(), 2, "nonfoil", null, null).andExpect(status().isCreated());
		add(this.ownerToken, this.counterspell.getId(), 1, "foil", "mint", "es")
			.andExpect(status().isCreated());

		this.mockMvc.perform(get("/collection").param("search", "bolt").header("Authorization", this.ownerToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.collection", hasSize(1)))
			.andExpect(jsonPath("$.collection[0].card_name").value("Lightning Bolt"));

		// A blank filter is ignored rather than matching everything or returning an error.
		this.mockMvc.perform(get("/collection").param("search", " ").header("Authorization", this.ownerToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.collection", hasSize(2)));

		this.mockMvc.perform(get("/collection").param("set", "dmu").header("Authorization", this.ownerToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.total_entries").value(2));

		this.mockMvc.perform(get("/collection").param("rarity", "common").header("Authorization", this.ownerToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.collection", hasSize(1)))
			.andExpect(jsonPath("$.collection[0].card_name").value("Counterspell"));

		this.mockMvc.perform(get("/collection").param("finish", "foil").header("Authorization", this.ownerToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.collection", hasSize(1)))
			.andExpect(jsonPath("$.collection[0].card_name").value("Counterspell"));

		this.mockMvc
			.perform(get("/collection").param("condition", "mint").header("Authorization", this.ownerToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.collection", hasSize(1)));

		this.mockMvc
			.perform(get("/collection").param("language", "es").header("Authorization", this.ownerToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.collection", hasSize(1)));

		// Descending rarity puts rare before common.
		this.mockMvc
			.perform(get("/collection").param("sort", "rarity").param("direction", "desc")
				.header("Authorization", this.ownerToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.collection[0].card_name").value("Lightning Bolt"));

		this.mockMvc
			.perform(get("/collection").param("sort", "set").param("direction", "asc")
				.header("Authorization", this.ownerToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.collection", hasSize(2)));

		this.mockMvc
			.perform(get("/collection").param("sort", "quantity").param("direction", "desc")
				.header("Authorization", this.ownerToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.collection[0].quantity").value(2));

		this.mockMvc
			.perform(get("/collection").param("sort", "updated_at").param("direction", "desc")
				.header("Authorization", this.ownerToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.collection", hasSize(2)));

		this.mockMvc
			.perform(get("/collection").param("pagesize", "1").param("pagenumber", "1")
				.header("Authorization", this.ownerToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.collection", hasSize(1)))
			.andExpect(jsonPath("$.total_entries").value(2))
			.andExpect(jsonPath("$.total_cards").value(3))
			.andExpect(jsonPath("$.page_info.current_page").value(1))
			.andExpect(jsonPath("$.page_info.has_previous_page").value(true))
			.andExpect(jsonPath("$.page_info.has_next_page").value(false));

		this.mockMvc.perform(get("/collection").param("pagesize", "100")
				.param("pagenumber", String.valueOf(Integer.MAX_VALUE))
				.header("Authorization", this.ownerToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.collection", hasSize(0)))
			.andExpect(jsonPath("$.total_entries").value(2))
			.andExpect(jsonPath("$.page_info.current_page").value(10_000));

		this.mockMvc.perform(get("/collection").header("Authorization", this.otherToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.collection", hasSize(0)))
			.andExpect(jsonPath("$.total_entries").value(0));
	}

	@Test
	@DisplayName("Should replace only the quantity")
	void shouldUpdateQuantity() throws Exception {
		final long id = idOf(add(this.ownerToken, this.bolt.getId(), 2, null, null, null)
			.andExpect(status().isCreated())
			.andReturn().getResponse().getContentAsString());

		this.mockMvc
			.perform(put("/collection/{id}", id).header("Authorization", this.ownerToken)
				.contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":7}"))
			.andExpect(status().isOk())
			.andExpect(header().string("Cache-Control", "no-store"))
			.andExpect(jsonPath("$.quantity").value(7))
			.andExpect(jsonPath("$.finish").value("nonfoil"));

		assertThat(this.collectionEntryRepository.findByIdAndUserId(id, this.owner.getId()).orElseThrow().getQuantity())
			.isEqualTo(7);
	}

	@Test
	@DisplayName("Should hide another user's entry on update and delete")
	void shouldHideForeignEntries() throws Exception {
		final long id = idOf(add(this.ownerToken, this.bolt.getId(), 2, null, null, null)
			.andExpect(status().isCreated())
			.andReturn().getResponse().getContentAsString());

		this.mockMvc
			.perform(put("/collection/{id}", id).header("Authorization", this.otherToken)
				.contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":7}"))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.error").value("COLLECTION_ENTRY_NOT_FOUND"));

		this.mockMvc.perform(delete("/collection/{id}", id).header("Authorization", this.otherToken))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.error").value("COLLECTION_ENTRY_NOT_FOUND"));
	}

	@Test
	@DisplayName("Should delete once and then answer 404")
	void shouldDeleteAndThenNotFound() throws Exception {
		final long id = idOf(add(this.ownerToken, this.bolt.getId(), 2, null, null, null)
			.andExpect(status().isCreated())
			.andReturn().getResponse().getContentAsString());

		this.mockMvc.perform(delete("/collection/{id}", id).header("Authorization", this.ownerToken))
			.andExpect(status().isNoContent())
			.andExpect(header().string("Cache-Control", "no-store"));

		this.mockMvc.perform(delete("/collection/{id}", id).header("Authorization", this.ownerToken))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.error").value("COLLECTION_ENTRY_NOT_FOUND"));
	}

	@Test
	@DisplayName("Should reject a merge above the quantity cap")
	void shouldRejectQuantityLimit() throws Exception {
		add(this.ownerToken, this.bolt.getId(), 9999, null, null, null).andExpect(status().isCreated());

		add(this.ownerToken, this.bolt.getId(), 1, null, null, null)
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("COLLECTION_QUANTITY_LIMIT"));

		assertThat(this.collectionEntryRepository.findAll().getFirst().getQuantity()).isEqualTo(9999);
	}

	@Test
	@DisplayName("Should reject an unknown card")
	void shouldRejectUnknownCard() throws Exception {
		add(this.ownerToken, 999_999L, 1, null, null, null)
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.error").value("CARD_NOT_FOUND"));
	}

	@Test
	@DisplayName("Should reject invalid data and filters with stable codes")
	void shouldRejectInvalidData() throws Exception {
		add(this.ownerToken, this.bolt.getId(), 1, null, null, "ENGLISH")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("INVALID_COLLECTION_DATA"));

		this.mockMvc.perform(get("/collection").param("sort", "price").header("Authorization", this.ownerToken))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("INVALID_COLLECTION_DATA"));

		this.mockMvc
			.perform(put("/collection/{id}", 1).header("Authorization", this.ownerToken)
				.contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":0}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("INVALID_COLLECTION_DATA"));

		this.mockMvc.perform(get("/collection").param("rarity", "shiny").header("Authorization", this.ownerToken))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("INVALID_COLLECTION_DATA"));

		this.mockMvc.perform(get("/collection").param("set", "nope").header("Authorization", this.ownerToken))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("INVALID_COLLECTION_DATA"));
	}

	@Test
	@DisplayName("Should search literally and case-insensitively for wildcard characters")
	void shouldEscapeWildcards() throws Exception {
		final CardEntity percent = createCard("50% Off", "common", this.set);
		final CardEntity underscore = createCard("A_B", "common", this.set);
		final CardEntity backslash = createCard("Back\\Slash", "common", this.set);
		add(this.ownerToken, percent.getId(), 1, null, null, null).andExpect(status().isCreated());
		add(this.ownerToken, underscore.getId(), 1, null, null, null).andExpect(status().isCreated());
		add(this.ownerToken, backslash.getId(), 1, null, null, null).andExpect(status().isCreated());

		this.mockMvc.perform(get("/collection").param("search", "%").header("Authorization", this.ownerToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.total_entries").value(1))
			.andExpect(jsonPath("$.collection[0].card_name").value("50% Off"));

		this.mockMvc.perform(get("/collection").param("search", "50%").header("Authorization", this.ownerToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.total_entries").value(1))
			.andExpect(jsonPath("$.collection[0].card_name").value("50% Off"));

		this.mockMvc.perform(get("/collection").param("search", "a_b").header("Authorization", this.ownerToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.total_entries").value(1))
			.andExpect(jsonPath("$.collection[0].card_name").value("A_B"));

		this.mockMvc.perform(get("/collection").param("search", "_").header("Authorization", this.ownerToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.total_entries").value(1))
			.andExpect(jsonPath("$.collection[0].card_name").value("A_B"));

		this.mockMvc.perform(get("/collection").param("search", "\\").header("Authorization", this.ownerToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.total_entries").value(1))
			.andExpect(jsonPath("$.collection[0].card_name").value("Back\\Slash"));

		this.mockMvc
			.perform(get("/collection").param("search", "back\\slash").header("Authorization", this.ownerToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.total_entries").value(1))
			.andExpect(jsonPath("$.collection[0].card_name").value("Back\\Slash"));

		this.mockMvc.perform(get("/collection").param("search", "OFF").header("Authorization", this.ownerToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.total_entries").value(1))
			.andExpect(jsonPath("$.collection[0].card_name").value("50% Off"));

		this.mockMvc.perform(get("/collection").param("search", " ").header("Authorization", this.ownerToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.total_entries").value(3));
	}

	@Test
	@DisplayName("Should reject every invalid filter with the standard error envelope")
	void shouldRejectEveryInvalidFilter() throws Exception {
		add(this.ownerToken, this.bolt.getId(), 1, null, null, null).andExpect(status().isCreated());
		final String[][] invalidFilters = {
				{ "rarity", "shiny" },
				{ "set", "NOPE" },
				{ "finish", "shiny" },
				{ "condition", "perfect" },
				{ "language", "ENGLISH" },
				{ "sort", "price" },
				{ "direction", "sideways" } };

		for (final String[] filter : invalidFilters) {
			this.mockMvc
				.perform(get("/collection").param(filter[0], filter[1])
					.header("Authorization", this.ownerToken))
				.andExpect(status().isBadRequest())
				.andExpect(header().string("Cache-Control", "no-store"))
				.andExpect(jsonPath("$.success").value(false))
				.andExpect(jsonPath("$.error").value("INVALID_COLLECTION_DATA"))
				.andExpect(jsonPath("$.message").isNotEmpty())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.path").value("/collection"))
				.andExpect(jsonPath("$.timestamp").isNotEmpty());
		}
		assertThat(this.collectionEntryRepository.count()).isEqualTo(1);
	}

	@Test
	@DisplayName("Should normalize valid filters and combine them with pagination")
	void shouldNormalizeAndCombineFilters() throws Exception {
		add(this.ownerToken, this.bolt.getId(), 2, "nonfoil", "near_mint", "en")
			.andExpect(status().isCreated());
		add(this.ownerToken, this.counterspell.getId(), 1, "foil", "mint", "es")
			.andExpect(status().isCreated());

		this.mockMvc.perform(get("/collection")
				.param("search", " BOLT ")
				.param("set", " dmu ")
				.param("rarity", " RARE ")
				.param("finish", " NONFOIL ")
				.param("condition", " NEAR_MINT ")
				.param("language", " EN ")
				.param("pagesize", "1")
				.param("pagenumber", "0")
				.header("Authorization", this.ownerToken))
			.andExpect(status().isOk())
			.andExpect(header().string("Cache-Control", "no-store"))
			.andExpect(jsonPath("$.total_entries").value(1))
			.andExpect(jsonPath("$.total_cards").value(2))
			.andExpect(jsonPath("$.collection[0].card_name").value("Lightning Bolt"));
	}

	@Test
	@DisplayName("Should serialize updated_at with an explicit UTC offset in every response")
	void shouldSerializeUpdatedAtWithUtcOffset() throws Exception {
		final String createdBody = add(this.ownerToken, this.bolt.getId(), 2, null, null, null)
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.updated_at").isNotEmpty())
			.andReturn().getResponse().getContentAsString();
		final String createdText = this.objectMapper.readTree(createdBody).get("updated_at").asText();
		final long id = idOf(createdBody);
		assertThat(createdText).endsWith("Z");
		OffsetDateTime.parse(createdText);

		final String listBody = this.mockMvc
			.perform(get("/collection").header("Authorization", this.ownerToken))
			.andExpect(status().isOk())
			.andExpect(header().string("Cache-Control", "no-store"))
			.andExpect(jsonPath("$.collection[0].updated_at").isNotEmpty())
			.andReturn().getResponse().getContentAsString();
		final String listedText = this.objectMapper.readTree(listBody).get("collection").get(0).get("updated_at")
			.asText();
		assertThat(listedText).endsWith("Z");
		OffsetDateTime.parse(listedText);

		final String updatedBody = this.mockMvc
			.perform(put("/collection/{id}", id).header("Authorization", this.ownerToken)
				.contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":7}"))
			.andExpect(status().isOk())
			.andExpect(header().string("Cache-Control", "no-store"))
			.andExpect(jsonPath("$.updated_at").isNotEmpty())
			.andReturn().getResponse().getContentAsString();
		final String updatedText = this.objectMapper.readTree(updatedBody).get("updated_at").asText();
		assertThat(updatedText).endsWith("Z");
		final OffsetDateTime updatedAt = OffsetDateTime.parse(updatedText);
		final CollectionEntryEntity stored = this.collectionEntryRepository.findByIdAndUserId(id, this.owner.getId())
			.orElseThrow();
		assertThat(updatedAt.toInstant()).isEqualTo(stored.getUpdatedAt().toInstant());
	}

	private ResultActions add(String token, long cardId, int quantity, String finish, String condition,
			String language) throws Exception {
		return this.mockMvc.perform(post("/collection").header("Authorization", token)
			.contentType(MediaType.APPLICATION_JSON).content(addBody(cardId, quantity, finish, condition, language)));
	}

	private String addBody(long cardId, int quantity, String finish, String condition, String language)
			throws Exception {
		final Map<String, Object> body = new LinkedHashMap<>();
		body.put("card_id", cardId);
		body.put("quantity", quantity);
		if (finish != null) {
			body.put("finish", finish);
		}
		if (condition != null) {
			body.put("condition", condition);
		}
		if (language != null) {
			body.put("language", language);
		}
		return this.objectMapper.writeValueAsString(body);
	}

	private long idOf(String body) {
		try {
			return this.objectMapper.readTree(body).get("id").asLong();
		} catch (Exception ex) {
			throw new IllegalStateException(ex);
		}
	}

	private String bearer(UserEntity user) {
		return "Bearer " + this.jwtService.issueAccessToken(User.builder()
			.id(user.getId())
			.username(user.getUsername())
			.role(user.getRole())
			.build());
	}

	private UserEntity saveUser(String username, String email) {
		final UserEntity entity = new UserEntity();
		entity.setName(username);
		entity.setUsername(username);
		entity.setEmail(email);
		entity.setCountry("USA");
		entity.setHashedPassword(this.passwordHasher.hash(PASSWORD));
		entity.setRole("USER");
		entity.setIsActive(true);
		entity.setEmailVerifiedAt(LocalDateTime.now());
		entity.setCreatedAt(LocalDateTime.now());
		return this.userRepository.save(entity);
	}

	private CardEntity createCard(String name, String rarity, SetEntity cardSet) {
		final CardEntity card = new CardEntity();
		card.setName(name);
		card.setManaCost("{R}");
		card.setCmc(1);
		card.setColorIdentity("R");
		card.setTypeLine("Instant");
		card.setCardType("Instant");
		card.setRarity(rarity);
		card.setCardText(name + " text");
		card.setImageUrl("https://example.com/" + name.replace(" ", "") + ".jpg");
		card.setLanguage("en");
		card.setCollectorNumber("001");
		card.setCardSetId(cardSet.getId());
		card.setIsObsolete(false);
		card.setIsBasicLand(false);
		card.setFoil(false);
		card.setGameChanger(false);
		card.setPromo(false);
		card.setVariation(false);
		return this.cardRepository.save(card);
	}
}
