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
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("Deck editor operations HTTP integration tests")
@Transactional
@AutoConfigureMockMvc
class DeckEditorOpsHttpIntegrationTest extends PostgresIntegrationTest {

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
	private CardEntity bolt;
	private CardEntity boltAltArt;
	private CardEntity bears;
	private CardEntity companion;
	private Long folderId;

	@BeforeEach
	void setUp() {
		final String suffix = UUID.randomUUID().toString().substring(0, 8);
		this.owner = saveUser("editorowner" + suffix, "editorowner" + suffix + "@example.com", "USER");
		this.other = saveUser("editorother" + suffix, "editorother" + suffix + "@example.com", "USER");
		this.admin = saveUser("editoradmin" + suffix, "editoradmin" + suffix + "@example.com", "ADMIN");
		this.format = this.formatRepository.save(FormatEntity.builder()
			.name("Editor Ops " + suffix)
			.description("No legality or size rules")
			.minDeckSize(0)
			.maxCopies(4)
			.tracksLegality(false)
			.build());
		final UUID oracle = UUID.randomUUID();
		this.bolt = saveCard("Editor Bolt " + suffix, "Instant", oracle, 1);
		this.boltAltArt = saveCard("Editor Bolt Alt " + suffix, "Instant", oracle, 1);
		this.bears = saveCard("Editor Bears " + suffix, "Creature", UUID.randomUUID(), 2);
		this.companion = saveCard("Editor Companion " + suffix, "Creature", UUID.randomUUID(), 2);
		this.folderId = this.deckFolderService.create(this.owner.getId(), "Editor Folder " + suffix, null).getId();
	}

	@Test
	@DisplayName("Should move a whole row atomically and preserve metadata, cover, folder and added_at")
	void shouldMoveWholeRowAndPreserveMetadata() throws Exception {
		final LocalDateTime sourceAdded = LocalDateTime.of(2025, 3, 1, 10, 0);
		final LocalDateTime destinationAdded = LocalDateTime.of(2025, 3, 2, 11, 0);
		final DeckEntity deck = saveDeck("Move Whole Deck", this.owner, "draft", true);
		deck.setCompanionCardId(this.companion.getId());
		deck.setFolderId(this.folderId);
		deck.setCoverCardId(this.bolt.getId());
		deck.setCoverManual(true);
		this.deckRepository.saveAndFlush(deck);
		addRow(deck, this.bolt, 2, "main", "nonfoil", sourceAdded);
		addRow(deck, this.bolt, 1, "sideboard", "foil", destinationAdded);

		this.mockMvc.perform(post("/decks/{id}/cards/move", deck.getId())
				.header("Authorization", bearer(this.owner))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"card_id":%d,"from_section":"main","from_finish":"nonfoil",
						 "to_section":"sideboard","to_finish":"nonfoil"}
						""".formatted(this.bolt.getId())))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.version").value(2))
			.andExpect(jsonPath("$.deck_contents.length()").value(2))
			.andExpect(jsonPath("$.companion_card_id").value(this.companion.getId().intValue()))
			.andExpect(jsonPath("$.cover_card_id").value(this.bolt.getId().intValue()))
			.andExpect(jsonPath("$.folder_id").value(this.folderId.intValue()))
			.andExpect(jsonPath("$.status").value("draft"));

		assertThat(row(deck, this.bolt, "main", "nonfoil")).isNull();
		final CardInDeckEntity moved = row(deck, this.bolt, "sideboard", "nonfoil");
		assertThat(moved).isNotNull();
		assertThat(moved.getQuantity()).isEqualTo(2);
		assertThat(moved.getAddedAt()).isEqualTo(sourceAdded);
		final CardInDeckEntity untouched = row(deck, this.bolt, "sideboard", "foil");
		assertThat(untouched.getQuantity()).isEqualTo(1);
		assertThat(untouched.getAddedAt()).isEqualTo(destinationAdded);
		final DeckEntity stored = this.deckRepository.findById(deck.getId()).orElseThrow();
		assertThat(stored.getVersion()).isEqualTo(2L);
		assertThat(stored.getCompanionCardId()).isEqualTo(this.companion.getId());
		assertThat(stored.getFolderId()).isEqualTo(this.folderId);
		assertThat(stored.getCoverCardId()).isEqualTo(this.bolt.getId());
		assertThat(stored.isCoverManual()).isTrue();
	}

	@Test
	@DisplayName("Should move a partial quantity and merge into the destination row")
	void shouldMovePartialQuantityAndMerge() throws Exception {
		final LocalDateTime sourceAdded = LocalDateTime.of(2025, 3, 1, 10, 0);
		final LocalDateTime destinationAdded = LocalDateTime.of(2025, 3, 2, 11, 0);
		final DeckEntity deck = saveDeck("Move Merge Deck", this.owner, "draft", true);
		addRow(deck, this.bolt, 3, "main", "nonfoil", sourceAdded);
		addRow(deck, this.bolt, 1, "sideboard", "foil", destinationAdded);

		this.mockMvc.perform(post("/decks/{id}/cards/move", deck.getId())
				.header("Authorization", bearer(this.owner))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"card_id":%d,"from_section":"main","from_finish":"nonfoil",
						 "to_section":"sideboard","to_finish":"foil","quantity":2}
						""".formatted(this.bolt.getId())))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.version").value(2));

		final CardInDeckEntity source = row(deck, this.bolt, "main", "nonfoil");
		assertThat(source.getQuantity()).isEqualTo(1);
		assertThat(source.getAddedAt()).isEqualTo(sourceAdded);
		final CardInDeckEntity destination = row(deck, this.bolt, "sideboard", "foil");
		assertThat(destination.getQuantity()).isEqualTo(3);
		assertThat(destination.getAddedAt()).isEqualTo(destinationAdded);
	}

	@Test
	@DisplayName("Should set absolute quantity and enforce oracle copy limits across finishes and sections")
	void shouldSetAbsoluteQuantityAndEnforceOracleLimit() throws Exception {
		final LocalDateTime added = LocalDateTime.of(2025, 4, 1, 9, 0);
		final DeckEntity deck = saveDeck("Quantity Deck", this.owner, "draft", true);
		addRow(deck, this.bolt, 1, "main", "nonfoil", added);
		addRow(deck, this.bolt, 1, "main", "foil", added.plusMinutes(1));
		addRow(deck, this.boltAltArt, 1, "sideboard", "nonfoil", added.plusMinutes(2));

		this.mockMvc.perform(put("/decks/{id}/cards/{cardId}", deck.getId(), this.bolt.getId())
				.param("section", "main")
				.param("finish", "nonfoil")
				.header("Authorization", bearer(this.owner))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"quantity\":2}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.version").value(2));

		assertThat(row(deck, this.bolt, "main", "nonfoil").getQuantity()).isEqualTo(2);
		assertThat(row(deck, this.bolt, "main", "nonfoil").getAddedAt()).isEqualTo(added);

		this.mockMvc.perform(put("/decks/{id}/cards/{cardId}", deck.getId(), this.bolt.getId())
				.param("section", "main")
				.param("finish", "nonfoil")
				.header("Authorization", bearer(this.owner))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"quantity\":3}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("DUPLICATE_CARD_LIMIT_EXCEEDED"));

		assertThat(row(deck, this.bolt, "main", "nonfoil").getQuantity()).isEqualTo(2);
		assertThat(this.deckRepository.findById(deck.getId()).orElseThrow().getVersion()).isEqualTo(2L);
	}

	@Test
	@DisplayName("Should enforce oracle copy limits when adding cards across finishes and sections")
	void shouldEnforceOracleLimitWhenAddingCards() throws Exception {
		final DeckEntity deck = saveDeck("Add Limit Deck", this.owner, "draft", true);
		addRow(deck, this.bolt, 3, "main", "nonfoil", LocalDateTime.now());
		addRow(deck, this.boltAltArt, 1, "sideboard", "foil", LocalDateTime.now());

		this.mockMvc.perform(post("/decks/{id}/cards", deck.getId())
				.header("Authorization", bearer(this.owner))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"card_id\":" + this.bolt.getId()
						+ ",\"quantity\":1,\"section\":\"main\",\"finish\":\"etched\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("DUPLICATE_CARD_LIMIT_EXCEEDED"));

		assertThat(row(deck, this.bolt, "main", "nonfoil").getQuantity()).isEqualTo(3);
		assertThat(this.cardInDeckRepository.findByDeckId(deck.getId())).hasSize(2);
		assertThat(this.deckRepository.findById(deck.getId()).orElseThrow().getVersion()).isEqualTo(1L);
	}

	@Test
	@DisplayName("Should enforce oracle copy limits when creating a deck with contents")
	void shouldEnforceOracleLimitWhenCreatingDeckWithContents() throws Exception {
		this.mockMvc.perform(post("/decks")
				.header("Authorization", bearer(this.owner))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"deck_name":"Create Limit Deck","format":%d,
						 "deck_contents":[
						   {"card_id":%d,"quantity":3,"section":"main","finish":"nonfoil"},
						   {"card_id":%d,"quantity":2,"section":"sideboard","finish":"foil"}
						 ]}
						""".formatted(this.format.getId(), this.bolt.getId(), this.boltAltArt.getId())))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("DUPLICATE_CARD_LIMIT_EXCEEDED"));
	}

	@Test
	@DisplayName("Should allow editing a maybeboard row when counted sections already exceed the copy limit")
	void shouldIgnoreMaybeboardWhenCheckingCopyLimits() throws Exception {
		final DeckEntity deck = saveDeck("Maybeboard Limit Deck", this.owner, "draft", true);
		addRow(deck, this.bolt, 5, "main", "nonfoil", LocalDateTime.now());
		addRow(deck, this.boltAltArt, 1, "maybeboard", "foil", LocalDateTime.now());

		this.mockMvc.perform(put("/decks/{id}/cards/{cardId}", deck.getId(), this.boltAltArt.getId())
				.param("section", "maybeboard")
				.param("finish", "foil")
				.header("Authorization", bearer(this.owner))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"quantity\":2}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.version").value(2));

		assertThat(row(deck, this.boltAltArt, "maybeboard", "foil").getQuantity()).isEqualTo(2);
		assertThat(row(deck, this.bolt, "main", "nonfoil").getQuantity()).isEqualTo(5);
	}

	@Test
	@DisplayName("Should enforce oracle copy limits when moving maybeboard cards into a counted section")
	void shouldEnforceOracleLimitWhenMovingIntoCountedSection() throws Exception {
		final DeckEntity deck = saveDeck("Move Limit Deck", this.owner, "draft", true);
		addRow(deck, this.bolt, 3, "main", "nonfoil", LocalDateTime.now());
		addRow(deck, this.boltAltArt, 1, "sideboard", "foil", LocalDateTime.now());
		addRow(deck, this.bolt, 1, "maybeboard", "etched", LocalDateTime.now());

		this.mockMvc.perform(post("/decks/{id}/cards/move", deck.getId())
				.header("Authorization", bearer(this.owner))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"card_id":%d,"from_section":"maybeboard","from_finish":"etched",
						 "to_section":"main","to_finish":"nonfoil"}
						""".formatted(this.bolt.getId())))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("DUPLICATE_CARD_LIMIT_EXCEEDED"));

		assertThat(row(deck, this.bolt, "maybeboard", "etched").getQuantity()).isEqualTo(1);
		assertThat(row(deck, this.bolt, "main", "nonfoil").getQuantity()).isEqualTo(3);
		assertThat(this.deckRepository.findById(deck.getId()).orElseThrow().getVersion()).isEqualTo(1L);
	}

	@Test
	@DisplayName("Should enforce oracle copy limits when replacing deck contents")
	void shouldEnforceOracleLimitWhenUpdatingDeckContents() throws Exception {
		final DeckEntity deck = saveDeck("Update Limit Deck", this.owner, "draft", true);
		addRow(deck, this.bolt, 1, "main", "nonfoil", LocalDateTime.now());

		this.mockMvc.perform(put("/decks/{id}", deck.getId())
				.header("Authorization", bearer(this.owner))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"deck_name":"Over Limit","format":%d,
						 "deck_contents":[
						   {"card_id":%d,"quantity":3,"section":"main","finish":"nonfoil"},
						   {"card_id":%d,"quantity":2,"section":"sideboard","finish":"foil"}
						 ]}
						""".formatted(this.format.getId(), this.bolt.getId(), this.boltAltArt.getId())))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("DUPLICATE_CARD_LIMIT_EXCEEDED"));

		assertThat(row(deck, this.bolt, "main", "nonfoil").getQuantity()).isEqualTo(1);
		assertThat(this.cardInDeckRepository.findByDeckId(deck.getId())).hasSize(1);
		assertThat(this.deckRepository.findById(deck.getId()).orElseThrow().getVersion()).isEqualTo(1L);
	}

	@Test
	@DisplayName("Should validate copy limits against the new format when PUT changes format and contents")
	void shouldValidateCopyLimitAgainstNewFormatOnUpdate() throws Exception {
		final String suffix = UUID.randomUUID().toString().substring(0, 8);
		final FormatEntity singleton = this.formatRepository.save(FormatEntity.builder()
			.name("Singleton " + suffix)
			.description("One copy per card")
			.minDeckSize(0)
			.maxCopies(1)
			.tracksLegality(false)
			.build());
		final DeckEntity deck = saveDeck("Format Change Limit Deck", this.owner, "draft", true);
		addRow(deck, this.bolt, 1, "main", "nonfoil", LocalDateTime.now());

		this.mockMvc.perform(put("/decks/{id}", deck.getId())
				.header("Authorization", bearer(this.owner))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"deck_name":"Now Singleton","format":%d,
						 "deck_contents":[{"card_id":%d,"quantity":2,"section":"main","finish":"nonfoil"}]}
						""".formatted(singleton.getId(), this.bolt.getId())))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("DUPLICATE_CARD_LIMIT_EXCEEDED"));

		final DeckEntity stored = this.deckRepository.findById(deck.getId()).orElseThrow();
		assertThat(stored.getFormatId()).isEqualTo(this.format.getId());
		assertThat(stored.getVersion()).isEqualTo(1L);
		assertThat(row(deck, this.bolt, "main", "nonfoil").getQuantity()).isEqualTo(1);
	}

	@Test
	@DisplayName("Should reject a format-only PUT that exceeds stored copy limits without writing")
	void shouldRejectFormatOnlyUpdateExceedingStoredCopyLimits() throws Exception {
		final String suffix = UUID.randomUUID().toString().substring(0, 8);
		final FormatEntity singleton = this.formatRepository.save(FormatEntity.builder()
			.name("Format Only Singleton " + suffix)
			.description("One copy per card")
			.minDeckSize(0)
			.maxCopies(1)
			.tracksLegality(false)
			.build());
		final LocalDateTime addedAt = LocalDateTime.of(2025, 9, 1, 9, 0);
		final DeckEntity deck = saveDeck("Format Only Limit Deck", this.owner, "draft", true);
		addRow(deck, this.bolt, 4, "main", "nonfoil", addedAt);

		this.mockMvc.perform(put("/decks/{id}", deck.getId())
				.header("Authorization", bearer(this.owner))
				.header("If-Match", "1")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"deck_name":"Now Singleton","format":%d}
						""".formatted(singleton.getId())))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("DUPLICATE_CARD_LIMIT_EXCEEDED"));

		final DeckEntity stored = this.deckRepository.findById(deck.getId()).orElseThrow();
		assertThat(stored.getFormatId()).isEqualTo(this.format.getId());
		assertThat(stored.getName()).isEqualTo("Format Only Limit Deck");
		assertThat(stored.getVersion()).isEqualTo(1L);
		assertThat(this.cardInDeckRepository.findByDeckId(deck.getId())).hasSize(1);
		final CardInDeckEntity row = row(deck, this.bolt, "main", "nonfoil");
		assertThat(row.getQuantity()).isEqualTo(4);
		assertThat(row.getAddedAt()).isEqualTo(addedAt);
	}

	@Test
	@DisplayName("Should apply a legal format-only PUT preserving cards and honoring If-Match")
	void shouldApplyLegalFormatOnlyUpdate() throws Exception {
		final String suffix = UUID.randomUUID().toString().substring(0, 8);
		final FormatEntity compatible = this.formatRepository.save(FormatEntity.builder()
			.name("Format Only Compatible " + suffix)
			.description("Up to four copies per card")
			.minDeckSize(0)
			.maxCopies(4)
			.tracksLegality(false)
			.build());
		final LocalDateTime addedAt = LocalDateTime.of(2025, 9, 2, 9, 0);
		final DeckEntity deck = saveDeck("Format Only Compatible Deck", this.owner, "draft", true);
		addRow(deck, this.bolt, 4, "main", "nonfoil", addedAt);

		this.mockMvc.perform(put("/decks/{id}", deck.getId())
				.header("Authorization", bearer(this.owner))
				.header("If-Match", "2")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"deck_name":"Stale Format Change","format":%d}
						""".formatted(compatible.getId())))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.error").value("STALE_DECK_VERSION"));
		assertThat(this.deckRepository.findById(deck.getId()).orElseThrow().getFormatId())
			.isEqualTo(this.format.getId());
		assertThat(this.deckRepository.findById(deck.getId()).orElseThrow().getVersion()).isEqualTo(1L);

		this.mockMvc.perform(put("/decks/{id}", deck.getId())
				.header("Authorization", bearer(this.owner))
				.header("If-Match", "1")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"deck_name":"Compatible Format","format":%d}
						""".formatted(compatible.getId())))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.format").value(compatible.getId().intValue()))
			.andExpect(jsonPath("$.deck_name").value("Compatible Format"))
			.andExpect(jsonPath("$.version").value(2))
			.andExpect(jsonPath("$.deck_contents.length()").value(1))
			.andExpect(jsonPath("$.deck_contents[0].quantity").value(4));

		final DeckEntity stored = this.deckRepository.findById(deck.getId()).orElseThrow();
		assertThat(stored.getFormatId()).isEqualTo(compatible.getId());
		assertThat(stored.getVersion()).isEqualTo(2L);
		assertThat(this.cardInDeckRepository.findByDeckId(deck.getId())).hasSize(1);
		final CardInDeckEntity row = row(deck, this.bolt, "main", "nonfoil");
		assertThat(row.getQuantity()).isEqualTo(4);
		assertThat(row.getAddedAt()).isEqualTo(addedAt);
	}

	@Test
	@DisplayName("Should reject a format-only PUT to a missing format without writing")
	void shouldRejectFormatOnlyUpdateToMissingFormat() throws Exception {
		final LocalDateTime addedAt = LocalDateTime.of(2025, 9, 3, 9, 0);
		final DeckEntity deck = saveDeck("Format Only Missing Format Deck", this.owner, "draft", true);
		addRow(deck, this.bolt, 1, "main", "nonfoil", addedAt);

		this.mockMvc.perform(put("/decks/{id}", deck.getId())
				.header("Authorization", bearer(this.owner))
				.header("If-Match", "1")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"deck_name":"Missing Format","format":2147483647}
						"""))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.error").value("FORMAT_NOT_FOUND"));

		final DeckEntity stored = this.deckRepository.findById(deck.getId()).orElseThrow();
		assertThat(stored.getFormatId()).isEqualTo(this.format.getId());
		assertThat(stored.getName()).isEqualTo("Format Only Missing Format Deck");
		assertThat(stored.getVersion()).isEqualTo(1L);
		final CardInDeckEntity row = row(deck, this.bolt, "main", "nonfoil");
		assertThat(row.getQuantity()).isEqualTo(1);
		assertThat(row.getAddedAt()).isEqualTo(addedAt);
	}

	@Test
	@DisplayName("Should reject identical moves, missing rows and destination overflow without writing")
	void shouldRejectInvalidEditorOperations() throws Exception {
		final DeckEntity deck = saveDeck("Invalid Moves Deck", this.owner, "draft", true);
		addRow(deck, this.bolt, 1, "main", "nonfoil", LocalDateTime.of(2025, 5, 1, 9, 0));

		this.mockMvc.perform(post("/decks/{id}/cards/move", deck.getId())
				.header("Authorization", bearer(this.owner))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"card_id":%d,"from_section":"main","from_finish":"nonfoil",
						 "to_section":"main","to_finish":"nonfoil"}
						""".formatted(this.bolt.getId())))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("INVALID_DECK_COMPOSITION"));

		this.mockMvc.perform(post("/decks/{id}/cards/move", deck.getId())
				.header("Authorization", bearer(this.owner))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"card_id":%d,"from_section":"sideboard","from_finish":"nonfoil",
						 "to_section":"main","to_finish":"foil"}
						""".formatted(this.bolt.getId())))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("INVALID_DECK_COMPOSITION"));

		this.mockMvc.perform(put("/decks/{id}/cards/{cardId}", deck.getId(), this.bears.getId())
				.param("section", "main")
				.header("Authorization", bearer(this.owner))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"quantity\":1}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("INVALID_DECK_COMPOSITION"));

		assertThat(this.deckRepository.findById(deck.getId()).orElseThrow().getVersion()).isEqualTo(1L);
		assertThat(this.cardInDeckRepository.findByDeckId(deck.getId())).hasSize(1);
	}

	@Test
	@DisplayName("Should return pending review decks to draft and clear review state on editor writes")
	void shouldResetPendingReviewOnEditorWrites() throws Exception {
		final LocalDateTime submitted = LocalDateTime.now().minusHours(1);
		final LocalDateTime reviewed = LocalDateTime.now().minusMinutes(30);
		final DeckEntity pendingMove = saveDeck("Pending Move Deck", this.owner, "pending_review", true);
		pendingMove.setSubmittedAt(submitted);
		pendingMove.setReviewedAt(reviewed);
		pendingMove.setReviewedBy(this.admin.getId());
		pendingMove.setReviewNote("Old review note");
		pendingMove.setCompanionCardId(this.companion.getId());
		pendingMove.setFolderId(this.folderId);
		pendingMove.setCoverCardId(this.bolt.getId());
		pendingMove.setCoverManual(true);
		this.deckRepository.saveAndFlush(pendingMove);
		addRow(pendingMove, this.bolt, 2, "main", "nonfoil", LocalDateTime.of(2025, 6, 1, 9, 0));

		this.mockMvc.perform(post("/decks/{id}/cards/move", pendingMove.getId())
				.header("Authorization", bearer(this.owner))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"card_id":%d,"from_section":"main","to_section":"sideboard","quantity":1}
						""".formatted(this.bolt.getId())))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("draft"))
			.andExpect(jsonPath("$.version").value(2))
			.andExpect(jsonPath("$.submitted_at").doesNotExist())
			.andExpect(jsonPath("$.review_note").doesNotExist())
			.andExpect(jsonPath("$.companion_card_id").value(this.companion.getId().intValue()))
			.andExpect(jsonPath("$.cover_card_id").value(this.bolt.getId().intValue()))
			.andExpect(jsonPath("$.folder_id").value(this.folderId.intValue()));

		final DeckEntity storedMove = this.deckRepository.findById(pendingMove.getId()).orElseThrow();
		assertThat(storedMove.getSubmittedAt()).isNull();
		assertThat(storedMove.getReviewedAt()).isNull();
		assertThat(storedMove.getReviewedBy()).isNull();
		assertThat(storedMove.getReviewNote()).isNull();

		final DeckEntity pendingQuantity = saveDeck("Pending Quantity Deck", this.owner, "pending_review", true);
		pendingQuantity.setSubmittedAt(submitted);
		pendingQuantity.setReviewNote("Old review note");
		pendingQuantity.setCompanionCardId(this.companion.getId());
		this.deckRepository.saveAndFlush(pendingQuantity);
		addRow(pendingQuantity, this.bolt, 1, "main", "nonfoil", LocalDateTime.of(2025, 6, 2, 9, 0));

		this.mockMvc.perform(put("/decks/{id}/cards/{cardId}", pendingQuantity.getId(), this.bolt.getId())
				.param("section", "main")
				.param("finish", "nonfoil")
				.header("Authorization", bearer(this.owner))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"quantity\":2}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("draft"))
			.andExpect(jsonPath("$.version").value(2))
			.andExpect(jsonPath("$.submitted_at").doesNotExist())
			.andExpect(jsonPath("$.review_note").doesNotExist())
			.andExpect(jsonPath("$.companion_card_id").value(this.companion.getId().intValue()));
	}

	@Test
	@DisplayName("Should reject editor writes on published decks without changing rows or version")
	void shouldRejectPublishedDeckWrites() throws Exception {
		final DeckEntity published = saveDeck("Published Editor Deck", this.owner, "published", false);
		addRow(published, this.bolt, 1, "main", "nonfoil", LocalDateTime.of(2025, 7, 1, 9, 0));

		this.mockMvc.perform(post("/decks/{id}/cards/move", published.getId())
				.header("Authorization", bearer(this.owner))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"card_id":%d,"from_section":"main","to_section":"sideboard"}
						""".formatted(this.bolt.getId())))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("INVALID_DECK_COMPOSITION"));

		this.mockMvc.perform(put("/decks/{id}/cards/{cardId}", published.getId(), this.bolt.getId())
				.param("section", "main")
				.param("finish", "nonfoil")
				.header("Authorization", bearer(this.owner))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"quantity\":2}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("INVALID_DECK_COMPOSITION"));

		assertThat(this.deckRepository.findById(published.getId()).orElseThrow().getVersion()).isEqualTo(1L);
		assertThat(row(published, this.bolt, "main", "nonfoil").getQuantity()).isEqualTo(1);
	}

	@Test
	@DisplayName("Allows the owner to definitively delete a published deck")
	void shouldAllowDeletingPublishedDeck() throws Exception {
		final DeckEntity deck = saveDeck("Delete Published Deck", this.owner, "published", false);

		this.mockMvc.perform(delete("/decks/{id}", deck.getId())
				.header("Authorization", bearer(this.owner)))
			.andExpect(status().isNoContent());

		assertThat(this.deckRepository.findById(deck.getId())).isEmpty();
	}

	@Test
	@DisplayName("Should enforce write permissions for editor operations")
	void shouldEnforceEditorPermissions() throws Exception {
		final DeckEntity deck = saveDeck("Permissions Editor Deck", this.owner, "draft", true);
		addRow(deck, this.bolt, 1, "main", "nonfoil", LocalDateTime.of(2025, 8, 1, 9, 0));

		final String move = """
				{"card_id":%d,"from_section":"main","to_section":"sideboard"}
				""".formatted(this.bolt.getId());

		this.mockMvc.perform(post("/decks/{id}/cards/move", deck.getId())
				.contentType(MediaType.APPLICATION_JSON)
				.content(move))
			.andExpect(status().isUnauthorized());

		this.mockMvc.perform(post("/decks/{id}/cards/move", deck.getId())
				.header("Authorization", bearer(this.other))
				.contentType(MediaType.APPLICATION_JSON)
				.content(move))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.error").value("DECK_NOT_FOUND"));

		final DeckEntity published = saveDeck("Public Editor Deck", this.owner, "published", false);
		addRow(published, this.bolt, 1, "main", "nonfoil", LocalDateTime.of(2025, 8, 2, 9, 0));

		this.mockMvc.perform(post("/decks/{id}/cards/move", published.getId())
				.header("Authorization", bearer(this.other))
				.contentType(MediaType.APPLICATION_JSON)
				.content(move))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.error").value("FORBIDDEN"));

		this.mockMvc.perform(post("/decks/{id}/cards/move", deck.getId())
				.header("Authorization", bearer(this.admin))
				.contentType(MediaType.APPLICATION_JSON)
				.content(move))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.version").value(2));
	}

	@Test
	@DisplayName("Should honor If-Match on every deck write and never increment version on 409 or dry-run")
	void shouldHonorIfMatchAcrossDeckWrites() throws Exception {
		final MvcResult created = this.mockMvc.perform(post("/decks")
				.header("Authorization", bearer(this.owner))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"deck_name\":\"Versioned Deck\",\"format\":" + this.format.getId() + "}"))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.version").value(1))
			.andReturn();
		final long deckId = ((Number) JsonPath.read(created.getResponse().getContentAsString(), "$.id")).longValue();

		// PUT /decks/{id}
		this.mockMvc.perform(put("/decks/{id}", deckId)
				.header("Authorization", bearer(this.owner))
				.header("If-Match", "\"1\"")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"deck_name\":\"Renamed Once\",\"format\":" + this.format.getId() + "}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.version").value(2))
			.andExpect(jsonPath("$.deck_name").value("Renamed Once"));
		this.mockMvc.perform(put("/decks/{id}", deckId)
				.header("Authorization", bearer(this.owner))
				.header("If-Match", "1")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"deck_name\":\"Stale Rename\",\"format\":" + this.format.getId() + "}"))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.error").value("STALE_DECK_VERSION"));
		assertThat(this.deckRepository.findById(deckId).orElseThrow().getName()).isEqualTo("Renamed Once");

		// POST /decks/{id}/cards
		this.mockMvc.perform(post("/decks/{id}/cards", deckId)
				.header("Authorization", bearer(this.owner))
				.header("If-Match", "W/\"2\"")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"card_id\":" + this.bolt.getId() + ",\"quantity\":1,\"section\":\"main\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.version").value(3));
		this.mockMvc.perform(post("/decks/{id}/cards", deckId)
				.header("Authorization", bearer(this.owner))
				.header("If-Match", "2")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"card_id\":" + this.bears.getId() + ",\"quantity\":1,\"section\":\"main\"}"))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.error").value("STALE_DECK_VERSION"));
		assertThat(this.cardInDeckRepository.findByDeckId(deckId)).hasSize(1);

		// PUT /decks/{id}/cards/{card_id}
		this.mockMvc.perform(put("/decks/{id}/cards/{cardId}", deckId, this.bolt.getId())
				.param("section", "main")
				.param("finish", "nonfoil")
				.header("Authorization", bearer(this.owner))
				.header("If-Match", "3")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"quantity\":2}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.version").value(4));
		this.mockMvc.perform(put("/decks/{id}/cards/{cardId}", deckId, this.bolt.getId())
				.param("section", "main")
				.param("finish", "nonfoil")
				.header("Authorization", bearer(this.owner))
				.header("If-Match", "3")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"quantity\":3}"))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.error").value("STALE_DECK_VERSION"));
		assertThat(row(deckId, this.bolt, "main", "nonfoil").getQuantity()).isEqualTo(2);

		// PUT /decks/{id}/cover
		this.mockMvc.perform(put("/decks/{id}/cover", deckId)
				.header("Authorization", bearer(this.owner))
				.header("If-Match", "4")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"card_id\":" + this.bolt.getId() + "}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.version").value(5));
		this.mockMvc.perform(put("/decks/{id}/cover", deckId)
				.header("Authorization", bearer(this.owner))
				.header("If-Match", "4")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"card_id\":null}"))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.error").value("STALE_DECK_VERSION"));
		final DeckEntity afterCover = this.deckRepository.findById(deckId).orElseThrow();
		assertThat(afterCover.getCoverCardId()).isEqualTo(this.bolt.getId());
		assertThat(afterCover.isCoverManual()).isTrue();

		// PUT /decks/{id}/companion
		this.mockMvc.perform(put("/decks/{id}/companion", deckId)
				.header("Authorization", bearer(this.owner))
				.header("If-Match", "5")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"card_id\":" + this.companion.getId() + "}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.version").value(6));
		this.mockMvc.perform(put("/decks/{id}/companion", deckId)
				.header("Authorization", bearer(this.owner))
				.header("If-Match", "5")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"card_id\":null}"))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.error").value("STALE_DECK_VERSION"));
		assertThat(this.deckRepository.findById(deckId).orElseThrow().getCompanionCardId())
			.isEqualTo(this.companion.getId());

		// PUT /decks/{id}/folder
		this.mockMvc.perform(put("/decks/{id}/folder", deckId)
				.header("Authorization", bearer(this.owner))
				.header("If-Match", "6")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"folder_id\":" + this.folderId + "}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.version").value(7));
		this.mockMvc.perform(put("/decks/{id}/folder", deckId)
				.header("Authorization", bearer(this.owner))
				.header("If-Match", "6")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"folder_id\":null}"))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.error").value("STALE_DECK_VERSION"));
		assertThat(this.deckRepository.findById(deckId).orElseThrow().getFolderId()).isEqualTo(this.folderId);

		// Clear companion so the deck can be submitted later.
		this.mockMvc.perform(put("/decks/{id}/companion", deckId)
				.header("Authorization", bearer(this.owner))
				.header("If-Match", "7")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"card_id\":null}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.version").value(8));

		// POST /decks/{id}/import: dry-run ignores If-Match and never writes.
		this.mockMvc.perform(post("/decks/{id}/import", deckId)
				.header("Authorization", bearer(this.owner))
				.header("If-Match", "1")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"text\":\"1 " + this.bolt.getName() + "\",\"mode\":\"merge\",\"dry_run\":true}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.dry_run").value(true));
		assertThat(this.deckRepository.findById(deckId).orElseThrow().getVersion()).isEqualTo(8L);
		this.mockMvc.perform(post("/decks/{id}/import", deckId)
				.header("Authorization", bearer(this.owner))
				.header("If-Match", "8")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"text\":\"1 " + this.bolt.getName() + "\",\"mode\":\"merge\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.dry_run").value(false))
			.andExpect(jsonPath("$.deck.version").value(9));
		this.mockMvc.perform(post("/decks/{id}/import", deckId)
				.header("Authorization", bearer(this.owner))
				.header("If-Match", "8")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"text\":\"1 " + this.bolt.getName() + "\",\"mode\":\"merge\"}"))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.error").value("STALE_DECK_VERSION"));
		assertThat(row(deckId, this.bolt, "main", "nonfoil").getQuantity()).isEqualTo(3);

		// DELETE /decks/{id}/cards/{card_id}
		this.mockMvc.perform(delete("/decks/{id}/cards/{cardId}", deckId, this.bolt.getId())
				.param("quantity", "1")
				.param("section", "main")
				.param("finish", "nonfoil")
				.header("Authorization", bearer(this.owner))
				.header("If-Match", "9"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.version").value(10));
		this.mockMvc.perform(delete("/decks/{id}/cards/{cardId}", deckId, this.bolt.getId())
				.param("quantity", "1")
				.param("section", "main")
				.param("finish", "nonfoil")
				.header("Authorization", bearer(this.owner))
				.header("If-Match", "9"))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.error").value("STALE_DECK_VERSION"));
		assertThat(row(deckId, this.bolt, "main", "nonfoil").getQuantity()).isEqualTo(2);

		// POST /decks/{id}/cards/move
		this.mockMvc.perform(post("/decks/{id}/cards/move", deckId)
				.header("Authorization", bearer(this.owner))
				.header("If-Match", "10")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"card_id":%d,"from_section":"main","from_finish":"nonfoil",
						 "to_section":"sideboard","to_finish":"nonfoil","quantity":1}
						""".formatted(this.bolt.getId())))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.version").value(11));
		this.mockMvc.perform(post("/decks/{id}/cards/move", deckId)
				.header("Authorization", bearer(this.owner))
				.header("If-Match", "10")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"card_id":%d,"from_section":"main","from_finish":"nonfoil",
						 "to_section":"maybeboard","to_finish":"nonfoil","quantity":1}
						""".formatted(this.bolt.getId())))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.error").value("STALE_DECK_VERSION"));
		assertThat(row(deckId, this.bolt, "main", "nonfoil").getQuantity()).isEqualTo(1);
		assertThat(row(deckId, this.bolt, "sideboard", "nonfoil").getQuantity()).isEqualTo(1);

		// POST /decks/{id}/submit
		this.mockMvc.perform(post("/decks/{id}/submit", deckId)
				.header("Authorization", bearer(this.owner))
				.header("If-Match", "11"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.version").value(12))
			.andExpect(jsonPath("$.status").value("pending_review"));
		this.mockMvc.perform(post("/decks/{id}/submit", deckId)
				.header("Authorization", bearer(this.owner))
				.header("If-Match", "11"))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.error").value("STALE_DECK_VERSION"));
		assertThat(this.deckRepository.findById(deckId).orElseThrow().getStatus()).isEqualTo("pending_review");

		// POST /decks/{id}/unpublish
		this.mockMvc.perform(post("/decks/{id}/unpublish", deckId)
				.header("Authorization", bearer(this.owner))
				.header("If-Match", "12"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.version").value(13))
			.andExpect(jsonPath("$.status").value("draft"));
		this.mockMvc.perform(post("/decks/{id}/unpublish", deckId)
				.header("Authorization", bearer(this.owner))
				.header("If-Match", "12"))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.error").value("STALE_DECK_VERSION"));

		// Submit again and approve with an If-Match on the admin review.
		this.mockMvc.perform(post("/decks/{id}/submit", deckId)
				.header("Authorization", bearer(this.owner))
				.header("If-Match", "13"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.version").value(14));
		this.mockMvc.perform(post("/decks/{id}/review", deckId)
				.header("Authorization", bearer(this.admin))
				.header("If-Match", "14")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"decision\":\"approve\",\"note\":\"Looks good\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.version").value(15))
			.andExpect(jsonPath("$.status").value("published"));
		this.mockMvc.perform(post("/decks/{id}/review", deckId)
				.header("Authorization", bearer(this.admin))
				.header("If-Match", "14")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"decision\":\"reject\",\"note\":\"Stale\"}"))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.error").value("STALE_DECK_VERSION"));
		assertThat(this.deckRepository.findById(deckId).orElseThrow().getStatus()).isEqualTo("published");

		// Duplicate creates a fresh version 1.
		this.mockMvc.perform(post("/decks/{id}/duplicate", deckId)
				.header("Authorization", bearer(this.owner))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{}"))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.version").value(1));

		// Invalid If-Match is a controlled 400 without writing.
		this.mockMvc.perform(put("/decks/{id}/cover", deckId)
				.header("Authorization", bearer(this.admin))
				.header("If-Match", "not-a-version")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"card_id\":null}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("INVALID_DECK_COMPOSITION"));
		assertThat(this.deckRepository.findById(deckId).orElseThrow().getVersion()).isEqualTo(15L);

		// DELETE /decks/{id}
		this.mockMvc.perform(delete("/decks/{id}", deckId)
				.header("Authorization", bearer(this.owner))
				.header("If-Match", "14"))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.error").value("STALE_DECK_VERSION"));
		assertThat(this.deckRepository.findById(deckId)).isPresent();
		this.mockMvc.perform(delete("/decks/{id}", deckId)
				.header("Authorization", bearer(this.owner))
				.header("If-Match", "15"))
			.andExpect(status().isNoContent());
		assertThat(this.deckRepository.findById(deckId)).isEmpty();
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

	private CardEntity saveCard(String name, String typeLine, UUID oracleId, int cmc) {
		final CardEntity card = new CardEntity();
		card.setName(name);
		card.setOracleId(oracleId);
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

	private CardInDeckEntity addRow(DeckEntity deck, CardEntity card, int quantity, String section, String finish,
			LocalDateTime addedAt) {
		return this.cardInDeckRepository.saveAndFlush(CardInDeckEntity.builder()
			.deckId(deck.getId())
			.cardId(card.getId())
			.quantity(quantity)
			.section(section)
			.finish(finish)
			.addedAt(addedAt)
			.build());
	}

	private CardInDeckEntity row(DeckEntity deck, CardEntity card, String section, String finish) {
		return row(deck.getId(), card, section, finish);
	}

	private CardInDeckEntity row(Long deckId, CardEntity card, String section, String finish) {
		return this.cardInDeckRepository.findByDeckId(deckId)
			.stream()
			.filter(row -> row.getCardId().equals(card.getId()))
			.filter(row -> section.equals(row.getSection()))
			.filter(row -> finish.equals(row.getFinish()))
			.findFirst()
			.orElse(null);
	}
}
