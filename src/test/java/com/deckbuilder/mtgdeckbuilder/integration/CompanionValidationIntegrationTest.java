package com.deckbuilder.mtgdeckbuilder.integration;

import com.deckbuilder.mtgdeckbuilder.application.DeckValidationService;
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
import com.deckbuilder.mtgdeckbuilder.model.DeckIssue;
import com.deckbuilder.mtgdeckbuilder.model.DeckIssueCode;
import com.deckbuilder.mtgdeckbuilder.model.DeckStatus;
import com.deckbuilder.mtgdeckbuilder.model.DeckValidationResult;
import com.deckbuilder.mtgdeckbuilder.model.ValidationStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@Transactional
@DisplayName("Companion validation PostgreSQL integration tests")
class CompanionValidationIntegrationTest extends PostgresIntegrationTest {

	@Autowired
	private DeckValidationService deckValidationService;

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
	private UserRepository userRepository;

	private UserEntity owner;
	private FormatEntity casual;

	@BeforeEach
	void setUp() {
		this.owner = new UserEntity();
		this.owner.setUsername("companionvalidation");
		this.owner.setEmail("companionvalidation@example.com");
		this.owner.setName("Companion Validation");
		this.owner.setHashedPassword("hashed-password");
		this.owner.setCountry("US");
		this.owner.setCreatedAt(LocalDateTime.now());
		this.owner = this.userRepository.save(this.owner);
		this.casual = this.formatRepository.save(FormatEntity.builder()
			.name("Companion Validation Format")
			.description("No legality tracking")
			.minDeckSize(0)
			.tracksLegality(false)
			.build());
	}

	@Test
	@DisplayName("Should validate a valid companion loaded from PostgreSQL")
	void shouldValidateValidCompanion() {
		final CardEntity bolt = saveCard("Lightning Bolt", "Instant", "Instant", null, 1, UUID.randomUUID());
		final CardEntity lurrus = saveCard("Lurrus of the Dream-Den", "Creature", "Creature", null, 2,
				UUID.randomUUID());
		final DeckEntity deck = saveDeck(this.casual, "Companion Deck", lurrus.getId());
		addRow(deck, bolt, 1, "main");

		final DeckValidationResult result = this.deckValidationService.evaluate(deck.getId());

		assertThat(result.getValidationStatus()).isEqualTo(ValidationStatus.LEGAL);
		assertThat(result.getIssues()).isEmpty();
	}

	@Test
	@DisplayName("Should match companion and deck rows by oracle identity across printings")
	void shouldRejectCompanionPrintingByOracleIdentity() {
		final UUID oracleId = UUID.randomUUID();
		final CardEntity companion = saveCard("Lurrus of the Dream-Den", "Creature", "Creature", null, 2, oracleId);
		final CardEntity printing = saveCard("Lurrus of the Dream-Den", "Creature", "Creature", null, 2, oracleId);
		final DeckEntity deck = saveDeck(this.casual, "Printing Deck", companion.getId());
		addRow(deck, printing, 1, "main");

		final DeckValidationResult result = this.deckValidationService.evaluate(deck.getId());

		final DeckIssue issue = result.getIssues().stream()
			.filter(candidate -> candidate.getCode() == DeckIssueCode.COMPANION_RULE_VIOLATION)
			.findFirst()
			.orElseThrow();
		assertThat(issue.getCardId()).isEqualTo(printing.getId());
		assertThat(issue.getMessage()).contains("both the companion and a card in the deck");
	}

	@Test
	@DisplayName("Should reject a commander companion outside the commander color identity")
	void shouldRejectCommanderCompanionColorIdentity() {
		final FormatEntity commanderFormat = this.formatRepository.save(FormatEntity.builder()
			.name("Companion Commander Format")
			.description("Requires a commander")
			.minDeckSize(0)
			.maxCopies(1)
			.singleton(true)
			.requiresCommander(true)
			.tracksLegality(false)
			.build());
		final CardEntity commander = saveCard("Legend", "Legendary Creature - Human", "Creature", "W", 3,
				UUID.randomUUID());
		final CardEntity companion = saveCard("Umori, the Collector", "Creature", "Creature", "U", 3,
				UUID.randomUUID());
		final DeckEntity deck = saveDeck(commanderFormat, "Commander Deck", companion.getId());
		addRow(deck, commander, 1, "main");
		this.deckCommanderRepository.save(new DeckCommanderEntity(deck.getId(), commander.getId()));

		final DeckValidationResult result = this.deckValidationService.evaluate(deck.getId());

		assertThat(result.getIssues()).filteredOn(issue -> issue.getCode() == DeckIssueCode.COMPANION_RULE_VIOLATION)
			.isNotEmpty()
			.anyMatch(issue -> issue.getCardId().equals(companion.getId())
					&& issue.getMessage().contains("outside the commander identity"));
	}

	@Test
	@DisplayName("Should evaluate companion rules in batches for decks in one format")
	void shouldEvaluateCompanionsInBatch() {
		final CardEntity bolt = saveCard("Lightning Bolt", "Instant", "Instant", null, 1, UUID.randomUUID());
		final CardEntity lurrus = saveCard("Lurrus of the Dream-Den", "Creature", "Creature", null, 2,
				UUID.randomUUID());
		final CardEntity obosh = saveCard("Obosh, the Preypiercer", "Creature", "Creature", null, 5,
				UUID.randomUUID());
		final DeckEntity first = saveDeck(this.casual, "First Deck", lurrus.getId());
		final DeckEntity second = saveDeck(this.casual, "Second Deck", obosh.getId());
		addRow(first, bolt, 1, "main");
		addRow(second, bolt, 1, "main");

		final var results = this.deckValidationService.evaluateAll(List.of(first, second));

		assertThat(results).containsOnlyKeys(first.getId(), second.getId());
		assertThat(results.values()).allMatch(result -> result.getIssues().isEmpty());
		assertThat(results.values()).allMatch(result -> result.getStatus() == DeckStatus.DRAFT);
	}

	private DeckEntity saveDeck(FormatEntity format, String name, Long companionCardId) {
		final DeckEntity deck = new DeckEntity();
		deck.setName(name);
		deck.setFormatId(format.getId());
		deck.setUserId(this.owner.getId());
		deck.setStatus(DeckStatus.DRAFT.getValue());
		deck.setIsPrivate(true);
		deck.setCompanionCardId(companionCardId);
		return this.deckRepository.save(deck);
	}

	private void addRow(DeckEntity deck, CardEntity card, int quantity, String section) {
		this.cardInDeckRepository.saveAndFlush(CardInDeckEntity.builder()
			.deckId(deck.getId())
			.cardId(card.getId())
			.quantity(quantity)
			.section(section)
			.addedAt(LocalDateTime.now())
			.build());
	}

	private CardEntity saveCard(String name, String typeLine, String cardType, String colorIdentity, int cmc,
			UUID oracleId) {
		final CardEntity card = new CardEntity();
		card.setName(name);
		card.setOracleId(oracleId);
		card.setScryfallId(UUID.randomUUID());
		card.setManaCost("{1}");
		card.setCmc(cmc);
		card.setColorIdentity(colorIdentity);
		card.setRarity("rare");
		card.setCardType(cardType);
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
}
