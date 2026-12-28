package com.deckbuilder.mtgdeckbuilder.integration;

import com.deckbuilder.mtgdeckbuilder.application.DeckImportService;
import com.deckbuilder.mtgdeckbuilder.model.DeckImportMode;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.DeckNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CardInDeckRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CardRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.DeckCommanderRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.DeckRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.FormatRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.SetRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.UserRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardInDeckEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckCommanderEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.FormatEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.SetEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.UserEntity;
import com.deckbuilder.mtgdeckbuilder.model.DeckStatus;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("Deck list import")
@Transactional
@AutoConfigureMockMvc
@WithMockUser(username = "importowner")
class DeckImportIntegrationTest extends PostgresIntegrationTest {

	@Autowired
	private DeckRepository deckRepository;

	@Autowired
	private CardRepository cardRepository;

	@Autowired
	private SetRepository setRepository;

	@Autowired
	private FormatRepository formatRepository;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private CardInDeckRepository cardInDeckRepository;

	@Autowired
	private DeckCommanderRepository deckCommanderRepository;

	@Autowired
	private DeckImportService deckImportService;

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private PlatformTransactionManager transactionManager;

	private boolean cleanupNonTransactionalFixtures;

	private UserEntity owner;
	private UserEntity other;
	private FormatEntity standard;
	private FormatEntity commander;
	private SetEntity oldSet;
	private SetEntity newSet;
	private SetEntity undatedSet;
	private CardEntity boltOld;
	private CardEntity boltNew;
	private CardEntity boltNullDate;
	private CardEntity counterspell;
	private CardEntity negate;
	private CardEntity atraxa;
	private CardEntity fireIce;
	private CardEntity mountain;

	@BeforeEach
	void setUp() {
		this.owner = user("importowner");
		this.other = user("importother");
		this.standard = format("Import Standard", false);
		this.commander = format("Import Commander", true);
		this.oldSet = set("Import Old", "OLD", LocalDate.of(2010, 7, 15));
		this.newSet = set("Import New", "NEW", LocalDate.of(2023, 1, 1));
		this.boltOld = card("Lightning Bolt", this.oldSet, "146", false);
		this.boltNew = card("Lightning Bolt", this.newSet, "150", false);
		this.undatedSet = set("Import Undated", "UND", null);
		this.boltNullDate = card("Lightning Bolt", this.undatedSet, "999", false);
		this.counterspell = card("Counterspell", this.newSet, "55", false);
		this.negate = card("Negate", this.newSet, "69", false);
		this.atraxa = card("Atraxa, Praetors' Voice", this.newSet, "199", false);
		this.fireIce = card("Fire // Ice", this.newSet, "159", false);
		this.mountain = land("Mountain", this.newSet, "300");
	}

	@AfterEach
	void cleanUpNonTransactionalFixtures() {
		if (!this.cleanupNonTransactionalFixtures) {
			return;
		}
		new TransactionTemplate(this.transactionManager).execute(status -> {
			this.cardRepository.deleteAllById(List.of(this.boltOld.getId(), this.boltNew.getId(),
					this.boltNullDate.getId(), this.counterspell.getId(), this.negate.getId(), this.atraxa.getId(),
					this.fireIce.getId(), this.mountain.getId()));
			this.setRepository.deleteAllById(
					List.of(this.oldSet.getId(), this.newSet.getId(), this.undatedSet.getId()));
			this.formatRepository.deleteAllById(List.of(this.standard.getId(), this.commander.getId()));
			this.userRepository.deleteAllById(List.of(this.owner.getId(), this.other.getId()));
			return null;
		});
	}

	@Test
	@DisplayName("Previews without writing when dry_run is true")
	void shouldPreviewWithoutWriting() throws Exception {
		final DeckEntity deck = deck(this.standard, this.owner, false);
		addRow(deck, this.counterspell, 2, "main", "nonfoil");

		importRequest(deck, "\n2 Lightning Bolt\n\n", "merge", true)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.dry_run").value(true))
			.andExpect(jsonPath("$.summary.lines").value(1))
			.andExpect(jsonPath("$.summary.resolved").value(1))
			.andExpect(jsonPath("$.summary.unresolved").value(0))
			.andExpect(jsonPath("$.summary.ignored").value(0))
			.andExpect(jsonPath("$.deck").isEmpty());

		assertThat(this.cardInDeckRepository.findByDeckId(deck.getId())).hasSize(1);
		assertThat(row(deck, this.counterspell, "main", "nonfoil").getQuantity()).isEqualTo(2);
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	@DisplayName("Does not wait for a deck write lock during dry-run")
	void shouldNotLockDeckDuringDryRun() throws Exception {
		this.cleanupNonTransactionalFixtures = true;
		final DeckEntity deck = deck(this.standard, this.owner, false);
		addRow(deck, this.counterspell, 1, "main", "nonfoil");
		final CountDownLatch lockAcquired = new CountDownLatch(1);
		final CountDownLatch releaseLock = new CountDownLatch(1);
		final ExecutorService executor = Executors.newFixedThreadPool(2);
		final Future<?> lockHolder = executor.submit(() -> {
			final TransactionTemplate transaction = new TransactionTemplate(this.transactionManager);
			transaction.execute(status -> {
				this.deckRepository.findByIdForUpdate(deck.getId()).orElseThrow();
				lockAcquired.countDown();
				try {
					if (!releaseLock.await(10, TimeUnit.SECONDS)) {
						throw new IllegalStateException("Timed out waiting to release deck lock");
					}
				} catch (final InterruptedException exception) {
					Thread.currentThread().interrupt();
					throw new IllegalStateException(exception);
				}
				return null;
			});
		});

		try {
			assertThat(lockAcquired.await(10, TimeUnit.SECONDS)).isTrue();
			final var securityContext = SecurityContextHolder.getContext();
			final Future<?> preview = executor.submit(() -> {
				SecurityContextHolder.setContext(securityContext);
				try {
					return this.deckImportService.importDeck(deck.getId(), DeckImportMode.MERGE,
							"1 Lightning Bolt", true);
				} finally {
					SecurityContextHolder.clearContext();
				}
			});
			assertThat(preview.get(5, TimeUnit.SECONDS)).isNotNull();
		} catch (final TimeoutException exception) {
			throw new AssertionError("Dry-run blocked on the deck write lock", exception);
		} finally {
			releaseLock.countDown();
			lockHolder.get(5, TimeUnit.SECONDS);
			executor.shutdownNow();
			new TransactionTemplate(this.transactionManager).execute(status -> {
				this.cardInDeckRepository.deleteByDeckId(deck.getId());
				this.deckCommanderRepository.deleteByDeckId(deck.getId());
				this.deckRepository.deleteById(deck.getId());
				return null;
			});
		}
	}

	@Test
	@DisplayName("Merges quantities by card, section and finish")
	void shouldMergeAndSumByFinish() throws Exception {
		final DeckEntity deck = deck(this.standard, this.owner, false);
		addRow(deck, this.counterspell, 2, "main", "nonfoil");

		importRequest(deck, "2 Lightning Bolt *F*\n1 Lightning Bolt\n2 Counterspell", "merge", false)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.dry_run").value(false))
			.andExpect(jsonPath("$.summary.lines").value(3))
			.andExpect(jsonPath("$.summary.resolved").value(3))
			.andExpect(jsonPath("$.deck.main_board[*].card_id", hasItem(this.boltNew.getId().intValue())))
			.andExpect(jsonPath("$.deck.main_board[*].finish", hasItem("foil")));

		assertThat(row(deck, this.boltNew, "main", "foil").getQuantity()).isEqualTo(2);
		assertThat(row(deck, this.boltNew, "main", "nonfoil").getQuantity()).isEqualTo(1);
		assertThat(row(deck, this.counterspell, "main", "nonfoil").getQuantity()).isEqualTo(4);
	}

	@Test
	@DisplayName("Keeps untouched card rows when merging an import")
	void shouldKeepUntouchedRowsDuringMerge() throws Exception {
		final DeckEntity deck = deck(this.standard, this.owner, false);
		addRow(deck, this.counterspell, 2, "main", "nonfoil");
		final CardInDeckEntity original = row(deck, this.counterspell, "main", "nonfoil");
		final LocalDateTime addedAt = LocalDateTime.of(2020, 1, 1, 0, 0);
		original.setAddedAt(addedAt);
		this.cardInDeckRepository.saveAndFlush(original);
		final Long existingRowId = original.getId();

		importRequest(deck, "1 Lightning Bolt", "merge", false)
			.andExpect(status().isOk());

		assertThat(row(deck, this.counterspell, "main", "nonfoil").getId()).isEqualTo(existingRowId);
		assertThat(row(deck, this.counterspell, "main", "nonfoil").getQuantity()).isEqualTo(2);
		assertThat(row(deck, this.counterspell, "main", "nonfoil").getAddedAt()).isEqualTo(addedAt);
	}

	@Test
	@DisplayName("Replaces every row in replace mode")
	void shouldReplaceContents() throws Exception {
		final DeckEntity deck = deck(this.standard, this.owner, false);
		addRow(deck, this.counterspell, 2, "main", "nonfoil");

		importRequest(deck, "3 Negate", "replace", false)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.summary.resolved").value(1));

		final List<CardInDeckEntity> rows = this.cardInDeckRepository.findByDeckId(deck.getId());
		assertThat(rows).hasSize(1);
		assertThat(rows.getFirst().getCardId()).isEqualTo(this.negate.getId());
		assertThat(rows.getFirst().getQuantity()).isEqualTo(3);
	}

	@Test
	@DisplayName("Aborts a replace before writing when a card is unresolved")
	void shouldAbortReplaceOnUnresolvedCard() throws Exception {
		final DeckEntity deck = deck(this.standard, this.owner, false);
		addRow(deck, this.counterspell, 2, "main", "nonfoil");

		importRequest(deck, "1 Negate\n1 Unknown Card", "replace", false)
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("IMPORT_HAS_UNRESOLVED"));

		final List<CardInDeckEntity> rows = this.cardInDeckRepository.findByDeckId(deck.getId());
		assertThat(rows).hasSize(1);
		assertThat(rows.getFirst().getCardId()).isEqualTo(this.counterspell.getId());
		assertThat(rows.getFirst().getQuantity()).isEqualTo(2);
	}

	@Test
	@DisplayName("Merges resolved lines and reports unresolved ones")
	void shouldMergeResolvedLinesAndReportUnresolved() throws Exception {
		final DeckEntity deck = deck(this.standard, this.owner, false);
		addRow(deck, this.counterspell, 2, "main", "nonfoil");

		importRequest(deck, "1 Unknown Card\n1 Negate", "merge", false)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.summary.lines").value(2))
			.andExpect(jsonPath("$.summary.resolved").value(1))
			.andExpect(jsonPath("$.summary.unresolved").value(1))
			.andExpect(jsonPath("$.issues[*].code", hasItem("CARD_NOT_FOUND")));

		assertThat(row(deck, this.counterspell, "main", "nonfoil").getQuantity()).isEqualTo(2);
		assertThat(row(deck, this.negate, "main", "nonfoil").getQuantity()).isEqualTo(1);
	}

	@Test
	@DisplayName("Chooses the newest printing when the list omits set and collector")
	void shouldChooseNewestPrinting() throws Exception {
		final DeckEntity deck = deck(this.standard, this.owner, false);

		importRequest(deck, "1 Lightning Bolt", "merge", false).andExpect(status().isOk());

		assertThat(row(deck, this.boltNew, "main", "nonfoil").getQuantity()).isEqualTo(1);
		assertThat(row(deck, this.boltOld, "main", "nonfoil")).isNull();
		assertThat(row(deck, this.boltNullDate, "main", "nonfoil")).isNull();
	}

	@Test
	@DisplayName("Uses the exact set and collector when the list provides them")
	void shouldUseExactPrinting() throws Exception {
		final DeckEntity deck = deck(this.standard, this.owner, false);

		importRequest(deck, "1 Lightning Bolt (OLD) 146", "merge", false).andExpect(status().isOk());

		assertThat(row(deck, this.boltOld, "main", "nonfoil").getQuantity()).isEqualTo(1);
		assertThat(row(deck, this.boltNew, "main", "nonfoil")).isNull();
	}

	@Test
	@DisplayName("Resolves a card by its front face")
	void shouldResolveFrontFace() throws Exception {
		final DeckEntity deck = deck(this.standard, this.owner, false);

		importRequest(deck, "1 Fire", "merge", false).andExpect(status().isOk());

		assertThat(row(deck, this.fireIce, "main", "nonfoil").getQuantity()).isEqualTo(1);
	}

	@Test
	@DisplayName("Imports sideboard, maybeboard and etched finishes")
	void shouldImportSideboardMaybeboardAndEtched() throws Exception {
		final DeckEntity deck = deck(this.standard, this.owner, false);

		importRequest(deck,
				"Deck\n1 Lightning Bolt *E*\nSideboard\n1 Negate\nMaybeboard\n1 Counterspell",
				"replace", false).andExpect(status().isOk());

		assertThat(row(deck, this.boltNew, "main", "etched").getQuantity()).isEqualTo(1);
		assertThat(row(deck, this.negate, "sideboard", "nonfoil").getQuantity()).isEqualTo(1);
		assertThat(row(deck, this.counterspell, "maybeboard", "nonfoil").getQuantity()).isEqualTo(1);
	}

	@Test
	@DisplayName("Imports a companion without adding a card_deck row")
	void shouldImportCompanionWithoutAddingRow() throws Exception {
		final DeckEntity deck = deck(this.standard, this.owner, false);

		importRequest(deck, "Companion\n1 Negate\nDeck\n1 Lightning Bolt", "merge", false)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.summary.lines").value(2))
			.andExpect(jsonPath("$.summary.resolved").value(2))
			.andExpect(jsonPath("$.summary.unresolved").value(0))
			.andExpect(jsonPath("$.deck.companion_card_id").value(this.negate.getId().intValue()))
			.andExpect(jsonPath("$.deck.main_board[*].card_id", hasItem(this.boltNew.getId().intValue())));

		final List<CardInDeckEntity> rows = this.cardInDeckRepository.findByDeckId(deck.getId());
		assertThat(rows).hasSize(1);
		assertThat(rows.getFirst().getCardId()).isEqualTo(this.boltNew.getId());
		assertThat(row(deck, this.negate, "main", "nonfoil")).isNull();
		assertThat(this.deckRepository.findById(deck.getId()).orElseThrow().getCompanionCardId())
			.isEqualTo(this.negate.getId());
	}

	@Test
	@DisplayName("Keeps the stored companion on merge and clears it on replace without a section")
	void shouldPreserveOrClearCompanionDependingOnMode() throws Exception {
		final DeckEntity deck = deck(this.standard, this.owner, false);
		deck.setCompanionCardId(this.counterspell.getId());
		this.deckRepository.saveAndFlush(deck);

		importRequest(deck, "1 Negate", "merge", false)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.deck.companion_card_id").value(this.counterspell.getId().intValue()));
		assertThat(this.deckRepository.findById(deck.getId()).orElseThrow().getCompanionCardId())
			.isEqualTo(this.counterspell.getId());

		importRequest(deck, "1 Negate", "replace", false)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.deck.companion_card_id").doesNotExist());
		assertThat(this.deckRepository.findById(deck.getId()).orElseThrow().getCompanionCardId()).isNull();
		assertThat(row(deck, this.negate, "main", "nonfoil").getQuantity()).isEqualTo(1);
	}

	@Test
	@DisplayName("Replaces the companion on merge and accepts the Spanish header on replace")
	void shouldReplaceCompanionOnMergeAndReplace() throws Exception {
		final DeckEntity deck = deck(this.standard, this.owner, false);
		deck.setCompanionCardId(this.counterspell.getId());
		this.deckRepository.saveAndFlush(deck);

		importRequest(deck, "Companion\n1 Negate\nDeck\n1 Lightning Bolt", "merge", false)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.deck.companion_card_id").value(this.negate.getId().intValue()));
		assertThat(this.deckRepository.findById(deck.getId()).orElseThrow().getCompanionCardId())
			.isEqualTo(this.negate.getId());

		importRequest(deck, "Compa\u00f1ero\n1 Counterspell\nDeck\n1 Lightning Bolt", "replace", false)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.deck.companion_card_id").value(this.counterspell.getId().intValue()));
		assertThat(this.deckRepository.findById(deck.getId()).orElseThrow().getCompanionCardId())
			.isEqualTo(this.counterspell.getId());
		assertThat(row(deck, this.counterspell, "main", "nonfoil")).isNull();
	}

	@Test
	@DisplayName("Rejects companion quantity other than one and keeps merge state")
	void shouldRejectInvalidCompanionQuantity() throws Exception {
		final DeckEntity deck = deck(this.standard, this.owner, false);
		deck.setCompanionCardId(this.counterspell.getId());
		this.deckRepository.saveAndFlush(deck);

		importRequest(deck, "Companion\n2 Negate\nDeck\n1 Lightning Bolt", "merge", false)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.issues[*].code", hasItem("INVALID_QUANTITY")))
			.andExpect(jsonPath("$.deck.companion_card_id").value(this.counterspell.getId().intValue()));

		assertThat(row(deck, this.negate, "main", "nonfoil")).isNull();
		assertThat(row(deck, this.boltNew, "main", "nonfoil").getQuantity()).isEqualTo(1);
		assertThat(this.deckRepository.findById(deck.getId()).orElseThrow().getCompanionCardId())
			.isEqualTo(this.counterspell.getId());
	}

	@Test
	@DisplayName("Reports multiple companions and preview matches the applied result")
	void shouldReportMultipleCompanionsWithMatchingDryRun() throws Exception {
		final DeckEntity deck = deck(this.standard, this.owner, false);
		final String text = "Companion\n1 Negate\n1 Counterspell\nDeck\n1 Lightning Bolt";

		final String preview = importRequest(deck, text, "merge", true)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.dry_run").value(true))
			.andExpect(jsonPath("$.issues[*].code", hasItem("TOO_MANY_COMPANIONS")))
			.andExpect(jsonPath("$.deck").isEmpty())
			.andReturn().getResponse().getContentAsString();
		assertThat(this.deckRepository.findById(deck.getId()).orElseThrow().getCompanionCardId()).isNull();

		final String applied = importRequest(deck, text, "merge", false)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.dry_run").value(false))
			.andExpect(jsonPath("$.deck.companion_card_id").value(this.negate.getId().intValue()))
			.andReturn().getResponse().getContentAsString();

		assertThat(this.objectMapper.readTree(applied).get("summary"))
			.isEqualTo(this.objectMapper.readTree(preview).get("summary"));
		assertThat(this.objectMapper.readTree(applied).get("issues"))
			.isEqualTo(this.objectMapper.readTree(preview).get("issues"));
		assertThat(row(deck, this.negate, "main", "nonfoil")).isNull();
		assertThat(row(deck, this.counterspell, "main", "nonfoil")).isNull();
		assertThat(row(deck, this.boltNew, "main", "nonfoil").getQuantity()).isEqualTo(1);
	}

	@Test
	@DisplayName("Blocks replace on an unresolved companion and reports it on merge")
	void shouldHandleUnresolvedCompanion() throws Exception {
		final DeckEntity deck = deck(this.standard, this.owner, false);
		addRow(deck, this.counterspell, 2, "main", "nonfoil");
		deck.setCompanionCardId(this.negate.getId());
		this.deckRepository.saveAndFlush(deck);

		importRequest(deck, "Companion\n1 Unknown Companion\nDeck\n1 Lightning Bolt", "merge", true)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.summary.unresolved").value(1))
			.andExpect(jsonPath("$.issues[*].code", hasItem("CARD_NOT_FOUND")));

		importRequest(deck, "Companion\n1 Unknown Companion\nDeck\n1 Lightning Bolt", "replace", false)
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("IMPORT_HAS_UNRESOLVED"));

		final DeckEntity stored = this.deckRepository.findById(deck.getId()).orElseThrow();
		assertThat(stored.getCompanionCardId()).isEqualTo(this.negate.getId());
		assertThat(row(deck, this.counterspell, "main", "nonfoil").getQuantity()).isEqualTo(2);
		assertThat(row(deck, this.boltNew, "main", "nonfoil")).isNull();
	}

	@Test
	@DisplayName("Reports a missing printing without falling back to the name")
	void shouldReportMissingPrinting() throws Exception {
		final DeckEntity deck = deck(this.standard, this.owner, false);

		importRequest(deck, "1 Lightning Bolt (OLD) 999", "merge", false)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.issues[*].code", hasItem("PRINTING_NOT_FOUND")));

		assertThat(this.cardInDeckRepository.findByDeckId(deck.getId())).isEmpty();
	}

	@Test
	@DisplayName("Rejects commander lines outside a commander format")
	void shouldRejectCommandersOutsideCommanderFormat() throws Exception {
		final DeckEntity deck = deck(this.standard, this.owner, false);

		importRequest(deck, "Commander\n1 Atraxa, Praetors' Voice", "merge", false)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.issues[*].code", hasItem("COMMANDERS_NOT_ALLOWED")));

		assertThat(this.cardInDeckRepository.findByDeckId(deck.getId())).isEmpty();
	}

	@Test
	@DisplayName("Accepts two commanders and rejects the third")
	void shouldRejectTheThirdCommander() throws Exception {
		final DeckEntity deck = deck(this.commander, this.owner, false);

		importRequest(deck, "Commander\n1 Atraxa, Praetors' Voice\n1 Negate\n1 Counterspell", "merge", false)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.issues[*].code", hasItem("TOO_MANY_COMMANDERS")))
			.andExpect(jsonPath("$.deck.commander_card_ids", hasItem(this.atraxa.getId().intValue())))
			.andExpect(jsonPath("$.deck.commander_card_ids", hasItem(this.negate.getId().intValue())));

		assertThat(row(deck, this.atraxa, "main", "nonfoil").getQuantity()).isEqualTo(1);
		assertThat(row(deck, this.negate, "main", "nonfoil").getQuantity()).isEqualTo(1);
		assertThat(row(deck, this.counterspell, "main", "nonfoil")).isNull();
		assertThat(this.deckCommanderRepository.findByDeckId(deck.getId())).extracting(DeckCommanderEntity::getCardId)
			.containsExactlyInAnyOrder(this.atraxa.getId(), this.negate.getId());
	}

	@Test
	@DisplayName("Rejects a commander line with quantity other than one")
	void shouldRejectCommanderQuantity() throws Exception {
		final DeckEntity deck = deck(this.commander, this.owner, false);

		importRequest(deck, "Commander\n2 Atraxa, Praetors' Voice", "merge", false)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.issues[*].code", hasItem("INVALID_QUANTITY")));

		assertThat(this.cardInDeckRepository.findByDeckId(deck.getId())).isEmpty();
		assertThat(this.deckCommanderRepository.findByDeckId(deck.getId())).isEmpty();
	}

	@Test
	@DisplayName("Rejects a sideboard in a commander format")
	void shouldRejectSideboardInCommanderFormat() throws Exception {
		final DeckEntity deck = deck(this.commander, this.owner, false);

		importRequest(deck, "Commander\n1 Atraxa, Praetors' Voice\nSideboard\n1 Negate", "merge", false)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.issues[*].code", hasItem("SIDEBOARD_NOT_ALLOWED")));

		assertThat(row(deck, this.atraxa, "main", "nonfoil").getQuantity()).isEqualTo(1);
		assertThat(row(deck, this.negate, "main", "nonfoil")).isNull();
	}

	@Test
	@DisplayName("Deduplicates a commander listed twice")
	void shouldDeduplicateCommanders() throws Exception {
		final DeckEntity deck = deck(this.commander, this.owner, false);

		importRequest(deck, "Commander\n1 Atraxa, Praetors' Voice\n1 Atraxa, Praetors' Voice\nDeck\n1 Negate",
				"replace", false)
			.andExpect(status().isOk());

		assertThat(row(deck, this.atraxa, "main", "nonfoil").getQuantity()).isEqualTo(1);
		assertThat(row(deck, this.negate, "main", "nonfoil").getQuantity()).isEqualTo(1);
		assertThat(this.deckCommanderRepository.findByDeckId(deck.getId())).extracting(DeckCommanderEntity::getCardId)
			.containsExactly(this.atraxa.getId());
	}

	@Test
	@DisplayName("Keeps existing commanders on merge and respects the two-commander cap")
	void shouldKeepExistingCommandersOnMerge() throws Exception {
		final DeckEntity deck = deck(this.commander, this.owner, false);
		addRow(deck, this.atraxa, 1, "main", "nonfoil");
		addRow(deck, this.negate, 1, "main", "nonfoil");
		this.deckCommanderRepository.save(new DeckCommanderEntity(deck.getId(), this.atraxa.getId()));
		this.deckCommanderRepository.save(new DeckCommanderEntity(deck.getId(), this.negate.getId()));

		importRequest(deck, "Commander\n1 Counterspell", "merge", false)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.issues[*].code", hasItem("TOO_MANY_COMMANDERS")));

		assertThat(row(deck, this.counterspell, "main", "nonfoil")).isNull();
		assertThat(this.deckCommanderRepository.findByDeckId(deck.getId())).extracting(DeckCommanderEntity::getCardId)
			.containsExactlyInAnyOrder(this.atraxa.getId(), this.negate.getId());
	}

	@Test
	@DisplayName("Marks a card already in main as commander without adding another copy on merge")
	void shouldNotIncreaseExistingMainCardWhenImportedAsCommander() throws Exception {
		final DeckEntity deck = deck(this.commander, this.owner, false);
		addRow(deck, this.atraxa, 2, "main", "nonfoil");

		importRequest(deck, "Commander\n1 Atraxa, Praetors' Voice", "merge", false)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.deck.commander_card_ids", hasItem(this.atraxa.getId().intValue())));

		assertThat(row(deck, this.atraxa, "main", "nonfoil").getQuantity()).isEqualTo(2);
		assertThat(this.deckCommanderRepository.findByDeckId(deck.getId()))
			.extracting(DeckCommanderEntity::getCardId)
			.containsExactly(this.atraxa.getId());
	}

	@Test
	@DisplayName("Resets a pending review deck to draft and clears its review state")
	void shouldResetPendingReviewDeck() throws Exception {
		final DeckEntity deck = deck(this.standard, this.owner, false);
		deck.setStatus(DeckStatus.PENDING_REVIEW.getValue());
		deck.setSubmittedAt(LocalDateTime.now());
		deck.setReviewNote("previous rejection");
		this.deckRepository.saveAndFlush(deck);

		importRequest(deck, "1 Negate", "merge", false).andExpect(status().isOk());

		final DeckEntity updated = this.deckRepository.findById(deck.getId()).orElseThrow();
		assertThat(updated.getStatus()).isEqualTo(DeckStatus.DRAFT.getValue());
		assertThat(updated.getSubmittedAt()).isNull();
		assertThat(updated.getReviewNote()).isNull();
	}

	@Test
	@DisplayName("Preserves a manual cover while its card remains in the deck")
	void shouldPreserveManualCover() throws Exception {
		final DeckEntity deck = deck(this.standard, this.owner, false);
		addRow(deck, this.counterspell, 1, "main", "nonfoil");
		deck.setCoverManual(true);
		deck.setCoverCardId(this.counterspell.getId());
		this.deckRepository.saveAndFlush(deck);

		importRequest(deck, "1 Negate", "merge", false).andExpect(status().isOk());

		final DeckEntity updated = this.deckRepository.findById(deck.getId()).orElseThrow();
		assertThat(updated.getCoverCardId()).isEqualTo(this.counterspell.getId());
	}

	@Test
	@DisplayName("Derives a new cover when replace removes the manual one")
	void shouldDeriveCoverAfterReplace() throws Exception {
		final DeckEntity deck = deck(this.standard, this.owner, false);
		addRow(deck, this.counterspell, 1, "main", "nonfoil");
		deck.setCoverManual(true);
		deck.setCoverCardId(this.counterspell.getId());
		this.deckRepository.saveAndFlush(deck);

		importRequest(deck, "1 Negate", "replace", false).andExpect(status().isOk());

		final DeckEntity updated = this.deckRepository.findById(deck.getId()).orElseThrow();
		assertThat(updated.isCoverManual()).isFalse();
		assertThat(updated.getCoverCardId()).isEqualTo(this.negate.getId());
	}

	@Test
	@DisplayName("Derives a cover when the manual flag has no card")
	void shouldDeriveCoverWhenManualHasNoCard() throws Exception {
		final DeckEntity deck = deck(this.standard, this.owner, false);
		addRow(deck, this.counterspell, 1, "main", "nonfoil");
		deck.setCoverManual(true);
		deck.setCoverCardId(null);
		this.deckRepository.saveAndFlush(deck);

		importRequest(deck, "1 Negate", "merge", false).andExpect(status().isOk());

		final DeckEntity updated = this.deckRepository.findById(deck.getId()).orElseThrow();
		assertThat(updated.isCoverManual()).isFalse();
		assertThat(updated.getCoverCardId()).isEqualTo(this.negate.getId());
	}

	@Test
	@DisplayName("Uses a land as the cover when the deck has no non-land main card")
	void shouldDeriveCoverFromLand() throws Exception {
		final DeckEntity deck = deck(this.standard, this.owner, false);
		addRow(deck, this.mountain, 1, "main", "nonfoil");

		importRequest(deck, "1 Mountain", "replace", false).andExpect(status().isOk());

		final DeckEntity updated = this.deckRepository.findById(deck.getId()).orElseThrow();
		assertThat(updated.getCoverCardId()).isEqualTo(this.mountain.getId());
	}

	@Test
	@DisplayName("Aborts a replace with malformed lines and keeps the deck intact")
	void shouldAbortReplaceOnMalformedLine() throws Exception {
		final DeckEntity deck = deck(this.standard, this.owner, false);
		addRow(deck, this.counterspell, 2, "main", "nonfoil");
		deck.setCoverManual(true);
		deck.setCoverCardId(this.counterspell.getId());
		this.deckRepository.saveAndFlush(deck);

		importRequest(deck, "1 Negate\nnot a card", "replace", true)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.dry_run").value(true))
			.andExpect(jsonPath("$.issues[*].code", hasItem("INVALID_LINE")));

		importRequest(deck, "1 Negate\nnot a card", "replace", false)
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("IMPORT_HAS_UNRESOLVED"));

		assertThat(this.cardInDeckRepository.findByDeckId(deck.getId())).hasSize(1);
		assertThat(row(deck, this.counterspell, "main", "nonfoil").getQuantity()).isEqualTo(2);
		assertThat(row(deck, this.negate, "main", "nonfoil")).isNull();
		final DeckEntity stored = this.deckRepository.findById(deck.getId()).orElseThrow();
		assertThat(stored.getCoverCardId()).isEqualTo(this.counterspell.getId());
		assertThat(stored.isCoverManual()).isTrue();
	}

	@Test
	@DisplayName("Aborts a replace with composition issues and keeps the deck intact")
	void shouldAbortReplaceOnCompositionIssue() throws Exception {
		final DeckEntity deck = deck(this.standard, this.owner, false);
		addRow(deck, this.counterspell, 2, "main", "nonfoil");

		importRequest(deck, "1 Negate\nCommander\n1 Atraxa, Praetors' Voice", "replace", false)
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("IMPORT_HAS_UNRESOLVED"));

		assertThat(this.cardInDeckRepository.findByDeckId(deck.getId())).hasSize(1);
		assertThat(row(deck, this.counterspell, "main", "nonfoil").getQuantity()).isEqualTo(2);
		assertThat(row(deck, this.negate, "main", "nonfoil")).isNull();
		assertThat(row(deck, this.atraxa, "main", "nonfoil")).isNull();
	}

	@Test
	@DisplayName("Keeps the cover empty when the import leaves no rows")
	void shouldKeepCoverEmptyWhenNoRowsRemain() throws Exception {
		final DeckEntity deck = deck(this.standard, this.owner, false);

		importRequest(deck, "Commander\n1 Atraxa, Praetors' Voice", "merge", false)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.issues[*].code", hasItem("COMMANDERS_NOT_ALLOWED")));

		final DeckEntity updated = this.deckRepository.findById(deck.getId()).orElseThrow();
		assertThat(updated.getCoverCardId()).isNull();
	}

	@Test
	@DisplayName("Reports QUANTITY_LIMIT when merge would exceed the per-row cap")
	void shouldReportQuantityLimitOnMerge() throws Exception {
		final DeckEntity deck = deck(this.standard, this.owner, false);
		addRow(deck, this.boltNew, 9_999, "main", "nonfoil");

		importRequest(deck, "1 Lightning Bolt", "merge", true)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.dry_run").value(true))
			.andExpect(jsonPath("$.issues[*].code", hasItem("QUANTITY_LIMIT")));

		assertThat(row(deck, this.boltNew, "main", "nonfoil").getQuantity()).isEqualTo(9_999);

		importRequest(deck, "1 Lightning Bolt", "merge", false)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.issues[*].code", hasItem("QUANTITY_LIMIT")));

		assertThat(row(deck, this.boltNew, "main", "nonfoil").getQuantity()).isEqualTo(9_999);
	}

	@Test
	@DisplayName("Should reject a merge that exceeds the copy limit without changing stored rows")
	void shouldRejectMergeWhenCopyLimitWouldBeExceeded() throws Exception {
		final DeckEntity deck = deck(this.standard, this.owner, false);
		addRow(deck, this.boltNew, 4, "main", "nonfoil");

		importRequest(deck, "1 Lightning Bolt", "merge", true)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.issues[*].code", hasItem("COPY_LIMIT")));

		importRequest(deck, "1 Lightning Bolt", "merge", false)
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("DUPLICATE_CARD_LIMIT_EXCEEDED"));

		assertThat(row(deck, this.boltNew, "main", "nonfoil").getQuantity()).isEqualTo(4);
	}

	@Test
	@DisplayName("Should reject a replace over the copy limit but still allow incomplete draft imports")
	void shouldRejectReplaceCopyLimitAndKeepDraftCompletenessPermissive() throws Exception {
		final DeckEntity deck = deck(this.standard, this.owner, false);

		importRequest(deck, "5 Lightning Bolt", "replace", false)
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("IMPORT_HAS_UNRESOLVED"));
		assertThat(this.cardInDeckRepository.findByDeckId(deck.getId())).isEmpty();

		this.standard.setMinDeckSize(60);
		this.formatRepository.saveAndFlush(this.standard);
		importRequest(deck, "1 Negate", "replace", false)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.deck.validation_status").value("illegal"));
		assertThat(row(deck, this.negate, "main", "nonfoil").getQuantity()).isEqualTo(1);
	}

	@Test
	@DisplayName("Should return IMPORT_HAS_UNRESOLVED when a replace has both resolution and copy issues")
	void shouldAbortReplaceWithCombinedIssuesBeforeCopyLimitException() throws Exception {
		final DeckEntity deck = deck(this.standard, this.owner, false);
		addRow(deck, this.counterspell, 2, "main", "nonfoil");

		importRequest(deck, "5 Lightning Bolt\n1 Unknown Card", "replace", true)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.dry_run").value(true))
			.andExpect(jsonPath("$.issues[*].code", hasItem("CARD_NOT_FOUND")))
			.andExpect(jsonPath("$.issues[*].code", hasItem("COPY_LIMIT")));

		importRequest(deck, "5 Lightning Bolt\n1 Unknown Card", "replace", false)
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("IMPORT_HAS_UNRESOLVED"));

		final List<CardInDeckEntity> rows = this.cardInDeckRepository.findByDeckId(deck.getId());
		assertThat(rows).hasSize(1);
		assertThat(rows.getFirst().getCardId()).isEqualTo(this.counterspell.getId());
		assertThat(rows.getFirst().getQuantity()).isEqualTo(2);
	}

	@Test
	@DisplayName("Rejects a published deck")
	void shouldRejectPublishedDeck() throws Exception {
		final DeckEntity deck = deck(this.standard, this.owner, true);

		importRequest(deck, "1 Lightning Bolt", "merge", false)
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("INVALID_DECK_COMPOSITION"));
	}

	@Test
	@DisplayName("Fails importing into a missing deck")
	void shouldFailImportIntoMissingDeck() {
		org.assertj.core.api.Assertions.assertThatThrownBy(() -> this.deckImportService.importDeck(999_999L,
				DeckImportMode.MERGE, "1 Lightning Bolt", false))
			.isInstanceOf(DeckNotFoundException.class);
		org.assertj.core.api.Assertions.assertThatThrownBy(() -> this.deckImportService.importDeck(999_999L,
				DeckImportMode.MERGE, "1 Lightning Bolt", true))
			.isInstanceOf(DeckNotFoundException.class);
	}

	@Test
	@DisplayName("Hides a foreign private deck")
	@WithMockUser(username = "importother")
	void shouldHideForeignPrivateDeck() throws Exception {
		final DeckEntity deck = deck(this.standard, this.owner, false);

		importRequest(deck, "1 Lightning Bolt", "merge", false)
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.error").value("DECK_NOT_FOUND"));
	}

	@Test
	@DisplayName("Forbids importing into a foreign public deck")
	@WithMockUser(username = "importother")
	void shouldForbidForeignPublicDeck() throws Exception {
		final DeckEntity deck = deck(this.standard, this.owner, true);

		importRequest(deck, "1 Lightning Bolt", "merge", false)
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.error").value("FORBIDDEN"));
	}

	@Test
	@DisplayName("Requires authentication")
	@WithAnonymousUser
	void shouldRequireAuthentication() throws Exception {
		final DeckEntity deck = deck(this.standard, this.owner, false);

		importRequest(deck, "1 Lightning Bolt", "merge", false).andExpect(status().isUnauthorized());
	}

	@Test
	@DisplayName("Rejects text over 100000 characters")
	void shouldRejectOversizedText() throws Exception {
		final DeckEntity deck = deck(this.standard, this.owner, false);

		importRequest(deck, "1 Lightning Bolt" + " ".repeat(100_000), "merge", true)
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("INVALID_IMPORT_TEXT"));
	}

	@Test
	@DisplayName("Rejects text with more than 1000 non-empty lines")
	void shouldRejectTooManyLines() throws Exception {
		final DeckEntity deck = deck(this.standard, this.owner, false);
		final String text = IntStream.range(0, 1001)
			.mapToObj(index -> "1 Lightning Bolt")
			.collect(Collectors.joining("\n"));

		importRequest(deck, text, "merge", true)
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("INVALID_IMPORT_TEXT"));
	}

	@Test
	@DisplayName("Rejects more than 250 imported rows in one board")
	void shouldRejectTooManyRowsPerBoard() throws Exception {
		final DeckEntity deck = deck(this.standard, this.owner, false);
		final String text = IntStream.range(0, 251)
			.mapToObj(index -> "1 Lightning Bolt")
			.collect(Collectors.joining("\n"));

		importRequest(deck, text, "merge", true)
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("DECK_TOO_LARGE"));
	}

	@Test
	@DisplayName("Rejects text without card lines")
	void shouldRejectTextWithoutCardLines() throws Exception {
		final DeckEntity deck = deck(this.standard, this.owner, false);

		importRequest(deck, "// only a comment", "merge", true)
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("INVALID_IMPORT_TEXT"));
	}

	@Test
	@DisplayName("Rejects an empty text at the contract boundary")
	void shouldRejectEmptyText() throws Exception {
		final DeckEntity deck = deck(this.standard, this.owner, false);

		importRequest(deck, "", "merge", true)
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("INVALID_IMPORT_TEXT"));
	}

	private ResultActions importRequest(DeckEntity deck, String text, String mode, boolean dryRun)
			throws Exception {
		final Map<String, Object> body = new LinkedHashMap<>();
		body.put("text", text);
		body.put("mode", mode);
		body.put("dry_run", dryRun);
		return this.mockMvc.perform(post("/decks/{id}/import", deck.getId())
			.contentType(MediaType.APPLICATION_JSON)
			.content(this.objectMapper.writeValueAsString(body)));
	}

	private UserEntity user(String username) {
		final UserEntity user = new UserEntity();
		user.setUsername(username);
		user.setEmail(username + "@example.com");
		user.setName(username);
		user.setHashedPassword("hashed-password");
		user.setCountry("US");
		user.setCreatedAt(LocalDateTime.now());
		return this.userRepository.save(user);
	}

	private FormatEntity format(String name, boolean requiresCommander) {
		return this.formatRepository.save(FormatEntity.builder()
			.name(name)
			.description(name)
			.requiresCommander(requiresCommander)
			.build());
	}

	private SetEntity set(String name, String code, LocalDate releasedAt) {
		final SetEntity set = new SetEntity();
		set.setName(name);
		set.setCode(code);
		set.setReleasedAt(releasedAt);
		return this.setRepository.save(set);
	}

	private CardEntity card(String name, SetEntity set, String collectorNumber, boolean obsolete) {
		final CardEntity card = new CardEntity();
		card.setName(name);
		card.setManaCost("{R}");
		card.setCmc(1);
		card.setColorIdentity("R");
		card.setTypeLine("Instant");
		card.setCardType("Instant");
		card.setRarity("common");
		card.setCardText("Test text");
		card.setImageUrl("http://example.com/card.jpg");
		card.setLanguage("en");
		card.setCardSetId(set.getId());
		card.setCollectorNumber(collectorNumber);
		card.setIsObsolete(obsolete);
		card.setFoil(false);
		card.setGameChanger(false);
		card.setPromo(false);
		card.setVariation(false);
		card.setScryfallId(UUID.randomUUID());
		card.setOracleId(UUID.randomUUID());
		return this.cardRepository.save(card);
	}

	private CardEntity land(String name, SetEntity set, String collectorNumber) {
		final CardEntity card = card(name, set, collectorNumber, false);
		card.setTypeLine("Basic Land — Mountain");
		card.setCardType("Land");
		return this.cardRepository.save(card);
	}

	private DeckEntity deck(FormatEntity format, UserEntity user, boolean published) {
		final DeckEntity deck = new DeckEntity();
		deck.setName("Import deck");
		deck.setFormatId(format.getId());
		deck.setUserId(user.getId());
		deck.setCreated(LocalDateTime.now());
		deck.setModified(LocalDateTime.now());
		deck.setIsPrivate(!published);
		if (published) {
			deck.setStatus(DeckStatus.PUBLISHED.getValue());
			deck.setPublishedAt(LocalDateTime.now());
		}
		return this.deckRepository.save(deck);
	}

	private CardInDeckEntity addRow(DeckEntity deck, CardEntity card, int quantity, String section, String finish) {
		return this.cardInDeckRepository.save(CardInDeckEntity.builder()
			.deckId(deck.getId())
			.cardId(card.getId())
			.quantity(quantity)
			.section(section)
			.finish(finish)
			.build());
	}

	private CardInDeckEntity row(DeckEntity deck, CardEntity card, String section, String finish) {
		return this.cardInDeckRepository.findByDeckId(deck.getId())
			.stream()
			.filter(row -> row.getCardId().equals(card.getId()))
			.filter(row -> section.equals(row.getSection()))
			.filter(row -> finish.equals(row.getFinish()))
			.findFirst()
			.orElse(null);
	}
}
