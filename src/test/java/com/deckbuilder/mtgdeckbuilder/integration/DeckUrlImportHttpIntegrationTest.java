package com.deckbuilder.mtgdeckbuilder.integration;

import com.deckbuilder.mtgdeckbuilder.infrastructure.CardInDeckRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CardRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.DeckCommanderRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.DeckRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.FormatRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.SetRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.UserRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.external.ExternalHttpResponse;
import com.deckbuilder.mtgdeckbuilder.infrastructure.external.ExternalHttpTransport;
import com.deckbuilder.mtgdeckbuilder.infrastructure.external.HostAddressResolver;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardInDeckEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.FormatEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.SetEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.UserEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.ExternalImportProperties;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.JwtService;
import com.deckbuilder.mtgdeckbuilder.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.net.InetAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("External deck URL import HTTP integration tests")
@Transactional
@AutoConfigureMockMvc
class DeckUrlImportHttpIntegrationTest extends PostgresIntegrationTest {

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
	private DeckCommanderRepository deckCommanderRepository;

	@Autowired
	private FormatRepository formatRepository;

	@Autowired
	private SetRepository setRepository;

	@Autowired
	private JwtService jwtService;

	@MockitoBean
	private ExternalHttpTransport transport;

	@MockitoBean
	private HostAddressResolver addressResolver;

	private UserEntity owner;
	private UserEntity other;
	private FormatEntity format;
	private DeckEntity deck;
	private CardEntity bolt;
	private CardEntity commander;
	private CardEntity companion;
	private CardEntity bear;
	private CardEntity maybe;
	private String suffix;
	private String setCode;

	@BeforeEach
	void setUp() {
		this.suffix = UUID.randomUUID().toString().substring(0, 8);
		this.owner = saveUser("urlowner" + this.suffix, "urlowner" + this.suffix + "@example.com");
		this.other = saveUser("urlother" + this.suffix, "urlother" + this.suffix + "@example.com");
		this.format = this.formatRepository.save(FormatEntity.builder()
			.name("URL Import " + this.suffix)
			.description("Commander-style import fixture")
			.minDeckSize(0)
			.maxCopies(4)
			.requiresCommander(false)
			.tracksLegality(false)
			.build());
		this.setCode = "TST" + this.suffix.toUpperCase(java.util.Locale.ROOT);
		final SetEntity set = new SetEntity();
		set.setName("Archidekt Set " + this.suffix);
		set.setCode(this.setCode);
		final SetEntity savedSet = this.setRepository.save(set);
		this.bolt = saveCard("Archidekt Bolt " + this.suffix, "Instant", 1);
		this.bolt.setCardSetId(savedSet.getId());
		this.bolt = this.cardRepository.save(this.bolt);
		this.commander = saveCard("Archidekt Commander " + this.suffix, "Creature", 3);
		this.companion = saveCard("Archidekt Companion " + this.suffix, "Creature", 2);
		this.bear = saveCard("Archidekt Bear " + this.suffix, "Creature", 2);
		this.maybe = saveCard("Archidekt Maybe " + this.suffix, "Sorcery", 2);
		this.deck = new DeckEntity();
		this.deck.setName("URL Import Deck");
		this.deck.setUserId(this.owner.getId());
		this.deck.setFormatId(this.format.getId());
		this.deck.setStatus("draft");
		this.deck.setIsPrivate(true);
		this.deck = this.deckRepository.saveAndFlush(this.deck);
	}

	@Test
	@DisplayName("Should fetch an allowlisted Archidekt fixture, preview dry-run and apply replace with versioning")
	void shouldImportArchidektFixtureWithDryRunAndReplace() throws Exception {
		this.stubFixture(this.fixturePayload());

		this.mockMvc.perform(post("/decks/{id}/import-url", this.deck.getId())
				.header("Authorization", bearer(this.owner))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"url\":\"https://archidekt.com/decks/123/archidekt-fixture\","
						+ "\"mode\":\"replace\",\"dry_run\":true}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.dry_run").value(true))
			.andExpect(jsonPath("$.summary.resolved").value(4))
			.andExpect(jsonPath("$.deck").doesNotExist());

		final ArgumentCaptor<URI> uriCaptor = ArgumentCaptor.forClass(URI.class);
		verify(this.transport).get(uriCaptor.capture(), any(List.class), any(ExternalImportProperties.class));
		assertThat(uriCaptor.getValue()).isEqualTo(URI.create("https://archidekt.com/api/decks/123/"));
		assertThat(this.cardInDeckRepository.findByDeckId(this.deck.getId())).isEmpty();
		assertThat(this.deckRepository.findById(this.deck.getId()).orElseThrow().getVersion()).isEqualTo(1L);

		this.mockMvc.perform(post("/decks/{id}/import-url", this.deck.getId())
				.header("Authorization", bearer(this.owner))
				.header("If-Match", "\"1\"")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"url\":\"https://archidekt.com/api/decks/123/\",\"mode\":\"replace\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.dry_run").value(false))
			.andExpect(jsonPath("$.deck.version").value(2))
			.andExpect(jsonPath("$.deck.companion_card_id").value(this.companion.getId().intValue()));

		final List<CardInDeckEntity> rows = this.cardInDeckRepository.findByDeckId(this.deck.getId());
		assertThat(rows).hasSize(3);
		assertThat(rows).noneMatch(row -> row.getCardId().equals(this.companion.getId()));
		assertThat(row(this.bolt, "main", "nonfoil").getQuantity()).isEqualTo(2);
		assertThat(row(this.bear, "sideboard", "foil").getQuantity()).isEqualTo(1);
		assertThat(row(this.maybe, "maybeboard", "etched").getQuantity()).isEqualTo(1);
		final DeckEntity stored = this.deckRepository.findById(this.deck.getId()).orElseThrow();
		assertThat(stored.getVersion()).isEqualTo(2L);
		assertThat(stored.getCompanionCardId()).isEqualTo(this.companion.getId());

		this.mockMvc.perform(post("/decks/{id}/import-url", this.deck.getId())
				.header("Authorization", bearer(this.owner))
				.header("If-Match", "1")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"url\":\"https://archidekt.com/decks/123/\",\"mode\":\"replace\"}"))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.error").value("STALE_DECK_VERSION"));
		verify(this.transport, org.mockito.Mockito.times(2)).get(any(URI.class), any(List.class),
				any(ExternalImportProperties.class));
		assertThat(this.cardInDeckRepository.findByDeckId(this.deck.getId())).hasSize(3);
	}

	@Test
	@DisplayName("Should import Archidekt commander and companion sections")
	void shouldImportArchidektCommanderSection() throws Exception {
		final FormatEntity commanderFormat = this.formatRepository.save(FormatEntity.builder()
			.name("URL Commander " + this.suffix)
			.minDeckSize(0)
			.maxCopies(4)
			.requiresCommander(true)
			.tracksLegality(false)
			.build());
		final DeckEntity commanderDeck = new DeckEntity();
		commanderDeck.setName("Commander URL Deck");
		commanderDeck.setUserId(this.owner.getId());
		commanderDeck.setFormatId(commanderFormat.getId());
		commanderDeck.setStatus("draft");
		commanderDeck.setIsPrivate(true);
		this.deckRepository.saveAndFlush(commanderDeck);
		this.stubFixture("""
				{"cards":[
				  {"quantity":1,"card":{"name":"Archidekt Bolt %s"},"categories":["Main"]},
				  {"quantity":1,"card":{"name":"Archidekt Commander %s"},"categories":["Commander"]},
				  {"quantity":1,"card":{"name":"Archidekt Companion %s"},"categories":["Companion"]}
				]}
				""".formatted(this.suffix, this.suffix, this.suffix));

		this.mockMvc.perform(post("/decks/{id}/import-url", commanderDeck.getId())
				.header("Authorization", bearer(this.owner))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"url\":\"https://archidekt.com/decks/77/\",\"mode\":\"replace\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.deck.status").value("draft"))
			.andExpect(jsonPath("$.deck.version").value(2))
			.andExpect(jsonPath("$.deck.companion_card_id").value(this.companion.getId().intValue()))
			.andExpect(jsonPath("$.deck.commander_card_ids[0]").value(this.commander.getId().intValue()));
		assertThat(this.deckCommanderRepository.findByDeckId(commanderDeck.getId()))
			.extracting(row -> row.getCardId()).containsExactly(this.commander.getId());
		assertThat(this.cardInDeckRepository.findByDeckId(commanderDeck.getId())).hasSize(2);
	}

	@Test
	@DisplayName("Should return pending review to draft and reject published decks before fetching")
	void shouldHandleLifecycleAndPublishedDecks() throws Exception {
		this.stubFixture(this.minimalFixturePayload());
		this.deck.setStatus("pending_review");
		this.deck.setSubmittedAt(LocalDateTime.now());
		this.deckRepository.saveAndFlush(this.deck);

		this.mockMvc.perform(post("/decks/{id}/import-url", this.deck.getId())
				.header("Authorization", bearer(this.owner))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"url\":\"https://archidekt.com/decks/42/\",\"mode\":\"merge\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.deck.status").value("draft"))
			.andExpect(jsonPath("$.deck.version").value(2));
		final DeckEntity reset = this.deckRepository.findById(this.deck.getId()).orElseThrow();
		assertThat(reset.getSubmittedAt()).isNull();

		reset.setStatus("published");
		reset.setIsPrivate(false);
		reset.setPublishedAt(LocalDateTime.now());
		this.deckRepository.saveAndFlush(reset);

		this.mockMvc.perform(post("/decks/{id}/import-url", this.deck.getId())
				.header("Authorization", bearer(this.owner))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"url\":\"https://archidekt.com/decks/42/\",\"mode\":\"merge\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("INVALID_DECK_COMPOSITION"));
		verify(this.transport, org.mockito.Mockito.times(1)).get(any(URI.class), any(List.class),
				any(ExternalImportProperties.class));
	}

	@Test
	@DisplayName("Should enforce owner/admin permissions and never fetch for unauthorized requests")
	void shouldEnforcePermissions() throws Exception {
		final String body = "{\"url\":\"https://archidekt.com/decks/42/\",\"mode\":\"merge\"}";
		this.mockMvc.perform(post("/decks/{id}/import-url", this.deck.getId())
				.contentType(MediaType.APPLICATION_JSON).content(body))
			.andExpect(status().isUnauthorized());
		this.mockMvc.perform(post("/decks/{id}/import-url", this.deck.getId())
				.header("Authorization", bearer(this.other))
				.contentType(MediaType.APPLICATION_JSON).content(body))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.error").value("DECK_NOT_FOUND"));

		final DeckEntity published = new DeckEntity();
		published.setName("URL Public Deck");
		published.setUserId(this.owner.getId());
		published.setFormatId(this.format.getId());
		published.setStatus("published");
		published.setIsPrivate(false);
		published.setPublishedAt(LocalDateTime.now());
		this.deckRepository.saveAndFlush(published);
		this.mockMvc.perform(post("/decks/{id}/import-url", published.getId())
				.header("Authorization", bearer(this.other))
				.contentType(MediaType.APPLICATION_JSON).content(body))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.error").value("FORBIDDEN"));
		verify(this.transport, never()).get(any(URI.class), any(List.class), any(ExternalImportProperties.class));
	}

	@Test
	@DisplayName("Should reject unsupported, invalid and disallowed URLs without fetching")
	void shouldRejectUnsafeUrlsWithoutFetching() throws Exception {
		final String[] urls = {
				"https://moxfield.com/decks/abc",
				"https://www.manabox.app/decks/abc",
				"https://evil.example/deck",
				"http://archidekt.com/decks/123/",
				"https://user:pass@archidekt.com/decks/123/",
				"https://archidekt.com:8443/decks/123/",
				"not a url",
				"https://archidekt.com/collection/123"
		};
		final String[] errors = {
				"IMPORT_URL_UNSUPPORTED",
				"IMPORT_URL_UNSUPPORTED",
				"INVALID_IMPORT_URL",
				"INVALID_IMPORT_URL",
				"INVALID_IMPORT_URL",
				"INVALID_IMPORT_URL",
				"INVALID_IMPORT_URL",
				"IMPORT_URL_UNSUPPORTED"
		};
		for (int index = 0; index < urls.length; index++) {
			final String urlJson = new tools.jackson.databind.ObjectMapper().writeValueAsString(urls[index]);
			this.mockMvc.perform(post("/decks/{id}/import-url", this.deck.getId())
					.header("Authorization", bearer(this.owner))
					.contentType(MediaType.APPLICATION_JSON)
					.content("{\"url\":" + urlJson + ",\"mode\":\"merge\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error").value(errors[index]));
		}
		verify(this.transport, never()).get(any(URI.class), any(List.class), any(ExternalImportProperties.class));
	}

	@Test
	@DisplayName("Should map malformed external payloads to a stable import URL content error")
	void shouldRejectMalformedExternalPayload() throws Exception {
		when(this.addressResolver.resolve("archidekt.com"))
			.thenReturn(List.of(InetAddress.getByName("93.184.216.34")));
		when(this.transport.get(any(URI.class), any(List.class), any(ExternalImportProperties.class)))
			.thenReturn(new ExternalHttpResponse(200, null, "{not-json".getBytes(StandardCharsets.UTF_8)));

		this.mockMvc.perform(post("/decks/{id}/import-url", this.deck.getId())
				.header("Authorization", bearer(this.owner))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"url\":\"https://archidekt.com/decks/42/\",\"mode\":\"merge\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("IMPORT_URL_INVALID_CONTENT"));
		assertThat(this.cardInDeckRepository.findByDeckId(this.deck.getId())).isEmpty();
		assertThat(this.deckRepository.findById(this.deck.getId()).orElseThrow().getVersion()).isEqualTo(1L);
	}

	private void stubFixture(String payload) throws Exception {
		when(this.addressResolver.resolve("archidekt.com"))
			.thenReturn(List.of(InetAddress.getByName("93.184.216.34")));
		when(this.transport.get(any(URI.class), any(List.class), any(ExternalImportProperties.class)))
			.thenReturn(new ExternalHttpResponse(200, null, payload.getBytes(StandardCharsets.UTF_8)));
	}

	private String minimalFixturePayload() {
		return """
				{"cards":[
				  {"quantity":1,"card":{"name":"Archidekt Bolt %s"},"categories":["Main"]}
				]}
				""".formatted(this.suffix);
	}

	private String fixturePayload() {
		return """
				{"id":123,"name":"Archidekt fixture","cards":[
				  {"quantity":2,"card":{"name":"Archidekt Bolt %s","edition":{"code":"%s","collectorNumber":"1"}},"categories":["Main"]},
				  {"quantity":1,"card":{"name":"Archidekt Companion %s"},"categories":["Companion"]},
				  {"quantity":1,"card":{"name":"Archidekt Bear %s"},"categories":["Sideboard"],"finish":"foil"},
				  {"quantity":1,"card":{"name":"Archidekt Maybe %s"},"categories":["Maybeboard"],"finish":"etched"}
				]}
				""".formatted(this.suffix, this.setCode, this.suffix, this.suffix, this.suffix);
	}

	private CardInDeckEntity row(CardEntity card, String section, String finish) {
		return this.cardInDeckRepository.findByDeckId(this.deck.getId()).stream()
			.filter(row -> row.getCardId().equals(card.getId()))
			.filter(row -> section.equals(row.getSection()))
			.filter(row -> finish.equals(row.getFinish()))
			.findFirst()
			.orElseThrow();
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
		card.setLanguage("en");
		card.setFoil(false);
		card.setPromo(false);
		card.setGameChanger(false);
		card.setIsBasicLand(false);
		card.setCollectorNumber("1");
		return this.cardRepository.save(card);
	}
}
