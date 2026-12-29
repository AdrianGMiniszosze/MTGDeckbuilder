package com.deckbuilder.mtgdeckbuilder.application;

import com.deckbuilder.mtgdeckbuilder.application.implement.DeckValidationServiceImpl;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CardInDeckRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CardLegalityRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CardRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.DeckCommanderRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.DeckRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.FormatRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.DeckNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.FormatNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidDeckCompositionException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardInDeckEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardLegalityEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckCommanderEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.FormatEntity;
import com.deckbuilder.mtgdeckbuilder.model.DeckIssue;
import com.deckbuilder.mtgdeckbuilder.model.DeckIssueCode;
import com.deckbuilder.mtgdeckbuilder.model.DeckStatus;
import com.deckbuilder.mtgdeckbuilder.model.DeckValidationResult;
import com.deckbuilder.mtgdeckbuilder.model.IssueSeverity;
import com.deckbuilder.mtgdeckbuilder.model.ValidationStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("Deck Validation Service Tests")
class DeckValidationServiceTest {

	private static final long DECK_ID = 1L;
	private static final long FORMAT_ID = 1L;

	@Mock
	private DeckRepository deckRepository;

	@Mock
	private CardRepository cardRepository;

	@Mock
	private FormatRepository formatRepository;

	@Mock
	private CardLegalityRepository cardLegalityRepository;

	@Mock
	private CardInDeckRepository cardInDeckRepository;

	@Mock
	private DeckCommanderRepository deckCommanderRepository;

	@InjectMocks
	private DeckValidationServiceImpl deckValidationService;

	private DeckEntity deck;

	@BeforeEach
	void setUp() {
		this.deck = new DeckEntity();
		this.deck.setId(DECK_ID);
		this.deck.setFormatId(FORMAT_ID);
		this.deck.setStatus(DeckStatus.DRAFT.getValue());
	}

	// ==================== LEGALITY ====================

	@Test
	@DisplayName("Should report a legal deck when every rule passes")
	void shouldReportLegalDeck() {
		final CardEntity bolt = card(1L, "Lightning Bolt", "Instant");
		given(baseFormat(), List.of(entry(10L, 1L, 4, "main")), List.of(bolt),
				List.of(legality(1L, FORMAT_ID, "legal")));

		final DeckValidationResult result = this.deckValidationService.evaluate(DECK_ID);

		assertThat(result.getDeckId()).isEqualTo(DECK_ID);
		assertThat(result.getStatus()).isEqualTo(DeckStatus.DRAFT);
		assertThat(result.getValidationStatus()).isEqualTo(ValidationStatus.LEGAL);
		assertThat(result.getIssues()).isEmpty();
		assertThat(result.hasErrors()).isFalse();
	}

	@Test
	@DisplayName("Should flag a banned card")
	void shouldFlagBannedCard() {
		final CardEntity lotus = card(1L, "Black Lotus", "Artifact");
		given(baseFormat(), List.of(entry(10L, 1L, 1, "main")), List.of(lotus),
				List.of(legality(1L, FORMAT_ID, "banned")));

		final DeckValidationResult result = this.deckValidationService.evaluate(DECK_ID);

		assertThat(result.getValidationStatus()).isEqualTo(ValidationStatus.ILLEGAL);
		final DeckIssue issue = singleIssue(result);
		assertThat(issue.getCode()).isEqualTo(DeckIssueCode.CARD_BANNED);
		assertThat(issue.getSeverity()).isEqualTo(IssueSeverity.ERROR);
		assertThat(issue.getCardId()).isEqualTo(1L);
		assertThat(issue.getDeckContentId()).isEqualTo(10L);
		assertThat(issue.getSection()).isEqualTo("main");
	}

	@Test
	@DisplayName("Should flag a card that is not legal in the format")
	void shouldFlagNotLegalCard() {
		final CardEntity card = card(1L, "Modern Only", "Instant");
		given(baseFormat(), List.of(entry(10L, 1L, 1, "main")), List.of(card),
				List.of(legality(1L, FORMAT_ID, "not_legal")));

		final DeckValidationResult result = this.deckValidationService.evaluate(DECK_ID);

		assertThat(singleIssue(result).getCode()).isEqualTo(DeckIssueCode.CARD_NOT_LEGAL);
	}

	@Test
	@DisplayName("Should warn when the format tracks legality but the card has no row")
	void shouldWarnUnknownLegality() {
		final CardEntity card = card(1L, "Unimported Card", "Instant");
		given(baseFormat(), List.of(entry(10L, 1L, 1, "main")), List.of(card), List.of());

		final DeckValidationResult result = this.deckValidationService.evaluate(DECK_ID);

		final DeckIssue issue = singleIssue(result);
		assertThat(issue.getCode()).isEqualTo(DeckIssueCode.LEGALITY_UNKNOWN);
		assertThat(issue.getSeverity()).isEqualTo(IssueSeverity.WARNING);
		assertThat(result.getValidationStatus()).isEqualTo(ValidationStatus.UNKNOWN);
		assertThat(result.hasErrors()).isFalse();
	}

	@Test
	@DisplayName("Should not warn about legality when the format does not track it")
	void shouldSkipLegalityWhenFormatDoesNotTrackIt() {
		final CardEntity card = card(1L, "Anything", "Instant");
		given(format(FORMAT_ID, 0, null, 15, 4, false, false), List.of(entry(10L, 1L, 1, "main")),
				List.of(card), List.of());

		final DeckValidationResult result = this.deckValidationService.evaluate(DECK_ID);

		assertThat(result.getIssues()).isEmpty();
		assertThat(result.getValidationStatus()).isEqualTo(ValidationStatus.LEGAL);
	}

	// ==================== COPY LIMITS ====================

	@Test
	@DisplayName("Should count copies across main and sideboard")
	void shouldCountCopiesAcrossSections() {
		final CardEntity bolt = card(1L, "Lightning Bolt", "Instant");
		given(baseFormat(), List.of(entry(10L, 1L, 4, "main"), entry(11L, 1L, 1, "sideboard")), List.of(bolt),
				List.of(legality(1L, FORMAT_ID, "legal")));

		final DeckValidationResult result = this.deckValidationService.evaluate(DECK_ID);

		final DeckIssue issue = singleIssue(result);
		assertThat(issue.getCode()).isEqualTo(DeckIssueCode.MAX_COPIES_EXCEEDED);
		assertThat(issue.getMessage()).contains("5 copies").contains("4");
		assertThat(issue.getDeckContentId()).isNull();
		assertThat(issue.getSection()).isNull();
	}

	@Test
	@DisplayName("Should count copies by oracle id across printings")
	void shouldCountCopiesByOracleId() {
		final UUID oracleId = UUID.randomUUID();
		final CardEntity first = card(1L, "Lightning Bolt", "Instant");
		first.setOracleId(oracleId);
		final CardEntity second = card(2L, "Lightning Bolt", "Instant");
		second.setOracleId(oracleId);

		given(baseFormat(), List.of(entry(10L, 1L, 3, "main"), entry(11L, 2L, 2, "main")), List.of(first, second),
				List.of(legality(1L, FORMAT_ID, "legal"), legality(2L, FORMAT_ID, "legal")));

		final DeckValidationResult result = this.deckValidationService.evaluate(DECK_ID);

		final DeckIssue issue = singleIssue(result);
		assertThat(issue.getCode()).isEqualTo(DeckIssueCode.MAX_COPIES_EXCEEDED);
		assertThat(issue.getMessage()).contains("5 copies");
	}

	@Test
	@DisplayName("Should allow any number of copies when copies_limit is zero")
	void shouldAllowUnlimitedCopiesWhenCardSaysSo() {
		final CardEntity petitioners = card(1L, "Persistent Petitioners", "Creature");
		petitioners.setCopiesLimit(0);
		given(baseFormat(), List.of(entry(10L, 1L, 20, "main")), List.of(petitioners),
				List.of(legality(1L, FORMAT_ID, "legal")));

		assertThat(this.deckValidationService.evaluate(DECK_ID).getIssues()).isEmpty();
	}

	@Test
	@DisplayName("Should allow up to the exact copies_limit the card sets")
	void shouldAllowExactCopiesLimit() {
		final CardEntity dwarves = card(1L, "Seven Dwarves", "Creature");
		dwarves.setCopiesLimit(7);
		given(baseFormat(), List.of(entry(10L, 1L, 7, "main")), List.of(dwarves),
				List.of(legality(1L, FORMAT_ID, "legal")));

		assertThat(this.deckValidationService.evaluate(DECK_ID).getIssues()).isEmpty();
	}

	@Test
	@DisplayName("Should flag when the exact copies_limit is exceeded")
	void shouldFlagExactCopiesLimitExceeded() {
		final CardEntity dwarves = card(1L, "Seven Dwarves", "Creature");
		dwarves.setCopiesLimit(7);
		given(baseFormat(), List.of(entry(10L, 1L, 8, "main")), List.of(dwarves),
				List.of(legality(1L, FORMAT_ID, "legal")));

		final DeckIssue issue = singleIssue(this.deckValidationService.evaluate(DECK_ID));
		assertThat(issue.getCode()).isEqualTo(DeckIssueCode.MAX_COPIES_EXCEEDED);
		assertThat(issue.getMessage()).contains("limit of 7");
	}

	@Test
	@DisplayName("Should exempt basic lands from the copy limit")
	void shouldExemptBasicLands() {
		final CardEntity mountain = card(1L, "Mountain", "Land");
		mountain.setIsBasicLand(true);
		given(baseFormat(), List.of(entry(10L, 1L, 20, "main")), List.of(mountain),
				List.of(legality(1L, FORMAT_ID, "legal")));

		assertThat(this.deckValidationService.evaluate(DECK_ID).getIssues()).isEmpty();
	}

	@Test
	@DisplayName("Should report a singleton violation instead of a copy-limit one")
	void shouldReportSingletonViolation() {
		final CardEntity card = card(1L, "Sol Ring", "Artifact");
		given(format(FORMAT_ID, 0, null, null, 4, true, true), List.of(entry(10L, 1L, 2, "main")), List.of(card),
				List.of(legality(1L, FORMAT_ID, "legal")));

		final DeckIssue issue = singleIssue(this.deckValidationService.evaluate(DECK_ID));
		assertThat(issue.getCode()).isEqualTo(DeckIssueCode.SINGLETON_VIOLATION);
	}

	@Test
	@DisplayName("Should restrict a card marked as restricted to one copy")
	void shouldRestrictRestrictedCards() {
		final CardEntity recall = card(1L, "Ancestral Recall", "Instant");
		given(baseFormat(), List.of(entry(10L, 1L, 2, "main")), List.of(recall),
				List.of(legality(1L, FORMAT_ID, "restricted")));

		assertThat(singleIssue(this.deckValidationService.evaluate(DECK_ID)).getCode())
				.isEqualTo(DeckIssueCode.MAX_COPIES_EXCEEDED);
	}

	@Test
	@DisplayName("Should ignore the maybeboard for copy limits and sizes")
	void shouldIgnoreMaybeboard() {
		final CardEntity bolt = card(1L, "Lightning Bolt", "Instant");
		given(format(FORMAT_ID, 0, 60, 15, 4, false, true), List.of(entry(10L, 1L, 100, "maybeboard")),
				List.of(bolt), List.of());

		assertThat(this.deckValidationService.evaluate(DECK_ID).getIssues()).isEmpty();
	}

	// ==================== SIZES ====================

	@Test
	@DisplayName("Should report a main deck below the format minimum")
	void shouldReportDeckTooSmall() {
		final CardEntity card = card(1L, "Filler", "Instant");
		given(format(FORMAT_ID, 60, null, 15, 4, false, true), List.of(entry(10L, 1L, 4, "main")), List.of(card),
				List.of(legality(1L, FORMAT_ID, "legal")));

		final DeckIssue issue = singleIssue(this.deckValidationService.evaluate(DECK_ID));
		assertThat(issue.getCode()).isEqualTo(DeckIssueCode.DECK_TOO_SMALL);
		assertThat(issue.getSection()).isEqualTo("main");
	}

	@Test
	@DisplayName("Should report a main deck above the format maximum")
	void shouldReportDeckTooLarge() {
		final CardEntity mountain = card(1L, "Mountain", "Land");
		mountain.setIsBasicLand(true);
		given(format(FORMAT_ID, 0, 60, 15, 4, false, true), List.of(entry(10L, 1L, 61, "main")),
				List.of(mountain), List.of(legality(1L, FORMAT_ID, "legal")));

		assertThat(singleIssue(this.deckValidationService.evaluate(DECK_ID)).getCode())
				.isEqualTo(DeckIssueCode.DECK_TOO_LARGE);
	}

	@Test
	@DisplayName("Should report a sideboard above the format maximum")
	void shouldReportSideboardTooLarge() {
		final CardEntity mountain = card(1L, "Mountain", "Land");
		mountain.setIsBasicLand(true);
		given(format(FORMAT_ID, 0, null, 15, 4, false, true), List.of(entry(10L, 1L, 16, "sideboard")),
				List.of(mountain), List.of(legality(1L, FORMAT_ID, "legal")));

		final DeckIssue issue = singleIssue(this.deckValidationService.evaluate(DECK_ID));
		assertThat(issue.getCode()).isEqualTo(DeckIssueCode.SIDEBOARD_TOO_LARGE);
		assertThat(issue.getSection()).isEqualTo("sideboard");
	}

	// ==================== COMPANIONS ====================

	@Test
	@DisplayName("Should report a per-card companion violation")
	void shouldReportCompanionPerCardRule() {
		this.deck.setCompanionCardId(99L);
		final CardEntity lurrus = card(99L, "Lurrus of the Dream-Den", "Creature");
		final CardEntity permanent = card(1L, "Expensive Permanent", "Artifact");
		permanent.setCmc(3);

		given(baseFormat(), List.of(entry(10L, 1L, 1, "main")), List.of(lurrus, permanent),
				List.of(legality(1L, FORMAT_ID, "legal")));

		final DeckIssue issue = singleIssue(this.deckValidationService.evaluate(DECK_ID));
		assertThat(issue.getCode()).isEqualTo(DeckIssueCode.COMPANION_RULE_VIOLATION);
		assertThat(issue.getCardId()).isEqualTo(1L);
		assertThat(issue.getMessage()).contains("Lurrus");
	}

	@Test
	@DisplayName("Should enforce Yorion's extra twenty cards")
	void shouldEnforceYorionDeckSize() {
		this.deck.setCompanionCardId(99L);
		final CardEntity yorion = card(99L, "Yorion, Sky Nomad", "Creature");
		final CardEntity mountain = card(1L, "Mountain", "Land");
		mountain.setIsBasicLand(true);

		given(format(FORMAT_ID, 60, null, null, 4, false, true), List.of(entry(10L, 1L, 79, "main")),
				List.of(yorion, mountain), List.of(legality(1L, FORMAT_ID, "legal")));

		final DeckIssue issue = singleIssue(this.deckValidationService.evaluate(DECK_ID));
		assertThat(issue.getCode()).isEqualTo(DeckIssueCode.COMPANION_RULE_VIOLATION);
		assertThat(issue.getMessage()).contains("Yorion").contains("80");
	}

	@Test
	@DisplayName("Should enforce Umori's single nonland type")
	void shouldEnforceUmoriDeckType() {
		this.deck.setCompanionCardId(99L);
		final CardEntity umori = card(99L, "Umori, the Collector", "Creature");
		final CardEntity instant = card(1L, "Instant", "Instant");
		final CardEntity artifactCreature = card(2L, "Artifact Creature", "Artifact Creature");

		given(baseFormat(), List.of(entry(10L, 1L, 1, "main"), entry(11L, 2L, 1, "main")),
				List.of(umori, instant, artifactCreature),
				List.of(legality(1L, FORMAT_ID, "legal"), legality(2L, FORMAT_ID, "legal")));

		final DeckIssue issue = singleIssue(this.deckValidationService.evaluate(DECK_ID));
		assertThat(issue.getCode()).isEqualTo(DeckIssueCode.COMPANION_RULE_VIOLATION);
		assertThat(issue.getMessage()).contains("Umori");
	}

	@Test
	@DisplayName("Should accept Umori when nonland cards share a type")
	void shouldAcceptUmoriSharedType() {
		this.deck.setCompanionCardId(99L);
		final CardEntity umori = card(99L, "Umori, the Collector", "Creature");
		final CardEntity artifactCreature = card(1L, "Artifact Creature", "Artifact Creature");
		final CardEntity creature = card(2L, "Creature", "Creature");

		given(baseFormat(), List.of(entry(10L, 1L, 1, "main"), entry(11L, 2L, 1, "main")),
				List.of(umori, artifactCreature, creature),
				List.of(legality(1L, FORMAT_ID, "legal"), legality(2L, FORMAT_ID, "legal")));

		final DeckValidationResult result = this.deckValidationService.evaluate(DECK_ID);

		assertThat(result.getIssues()).noneMatch(issue -> issue.getCode() == DeckIssueCode.COMPANION_RULE_VIOLATION);
	}

	@Test
	@DisplayName("Should enforce Zirda's activated-ability requirement")
	void shouldEnforceZirdaActivatedAbility() {
		this.deck.setCompanionCardId(99L);
		final CardEntity zirda = card(99L, "Zirda, the Dawnwaker", "Creature");
		final CardEntity artifact = card(1L, "Vanilla Artifact", "Artifact");
		artifact.setCardText("This artifact does nothing.");

		given(baseFormat(), List.of(entry(10L, 1L, 1, "main")), List.of(zirda, artifact),
				List.of(legality(1L, FORMAT_ID, "legal")));

		final DeckIssue issue = singleIssue(this.deckValidationService.evaluate(DECK_ID));
		assertThat(issue.getCode()).isEqualTo(DeckIssueCode.COMPANION_RULE_VIOLATION);
		assertThat(issue.getMessage()).contains("Zirda");
	}

	@Test
	@DisplayName("Should not apply companion rules when the deck has no companion")
	void shouldSkipCompanionRulesWithoutCompanion() {
		final CardEntity card = card(1L, "Anything", "Artifact");
		card.setCmc(5);

		given(baseFormat(), List.of(entry(10L, 1L, 1, "main")), List.of(card),
				List.of(legality(1L, FORMAT_ID, "legal")));

		assertThat(this.deckValidationService.evaluate(DECK_ID).getIssues()).isEmpty();
		verify(this.cardRepository, never()).findById(99L);
	}

	@Test
	@DisplayName("Should reject a card without the Companion ability")
	void shouldRejectCardWithoutCompanionAbility() {
		this.deck.setCompanionCardId(99L);
		final CardEntity notCompanion = card(99L, "Grizzly Bears", "Creature");
		final CardEntity bolt = card(1L, "Lightning Bolt", "Instant");

		given(baseFormat(), List.of(entry(10L, 1L, 1, "main")), List.of(notCompanion, bolt),
				List.of(legality(1L, FORMAT_ID, "legal")));

		final DeckIssue issue = singleIssue(this.deckValidationService.evaluate(DECK_ID));
		assertThat(issue.getCode()).isEqualTo(DeckIssueCode.COMPANION_RULE_VIOLATION);
		assertThat(issue.getCardId()).isEqualTo(99L);
		assertThat(issue.getMessage()).contains("does not have the Companion ability");
	}

	@Test
	@DisplayName("Should accept a keyword companion and not count it as a deck row")
	void shouldAcceptKeywordCompanionAndExcludeItFromDeckSize() {
		this.deck.setCompanionCardId(99L);
		final CardEntity companion = card(99L, "Custom Companion", "Creature");
		companion.setKeywords(List.of("Companion"));
		final FormatEntity format = format(FORMAT_ID, 1, null, 15, 4, false, true);

		given(format, List.of(), List.of(companion), List.of());

		final DeckValidationResult result = this.deckValidationService.evaluate(DECK_ID);

		final DeckIssue issue = singleIssue(result);
		assertThat(issue.getCode()).isEqualTo(DeckIssueCode.DECK_TOO_SMALL);
		assertThat(result.getIssues()).noneMatch(row -> row.getCode() == DeckIssueCode.COMPANION_RULE_VIOLATION);
	}

	@ParameterizedTest
	@ValueSource(strings = {"banned", "not_legal"})
	@DisplayName("Should reject a companion that is not legal in the format")
	void shouldRejectIllegalCompanion(String status) {
		this.deck.setCompanionCardId(99L);
		final CardEntity companion = card(99L, "Lurrus of the Dream-Den", "Creature");

		given(baseFormat(), List.of(), List.of(companion),
				List.of(legality(99L, FORMAT_ID, status)));

		final DeckIssue issue = singleIssue(this.deckValidationService.evaluate(DECK_ID));
		assertThat(issue.getCode()).isEqualTo(DeckIssueCode.COMPANION_RULE_VIOLATION);
		assertThat(issue.getCardId()).isEqualTo(99L);
		assertThat(issue.getMessage()).contains("cannot be a companion");
	}

	@Test
	@DisplayName("Should warn when the companion has no legality data")
	void shouldWarnUnknownCompanionLegality() {
		this.deck.setCompanionCardId(99L);
		final CardEntity companion = card(99L, "Lurrus of the Dream-Den", "Creature");
		final CardEntity bolt = card(1L, "Lightning Bolt", "Instant");
		when(this.deckRepository.findById(DECK_ID)).thenReturn(Optional.of(this.deck));
		when(this.formatRepository.findById(FORMAT_ID)).thenReturn(Optional.of(baseFormat()));
		when(this.cardInDeckRepository.findByDeckId(DECK_ID)).thenReturn(List.of(entry(10L, 1L, 1, "main")));
		when(this.cardRepository.findAllById(any())).thenReturn(List.of(bolt));
		when(this.cardRepository.findById(99L)).thenReturn(Optional.of(companion));
		when(this.cardLegalityRepository.findByFormatIdAndCardIdIn(eq(FORMAT_ID), any()))
				.thenReturn(List.of(legality(1L, FORMAT_ID, "legal")));

		final DeckValidationResult result = this.deckValidationService.evaluate(DECK_ID);

		final DeckIssue issue = singleIssue(result);
		assertThat(issue.getCode()).isEqualTo(DeckIssueCode.LEGALITY_UNKNOWN);
		assertThat(issue.getSeverity()).isEqualTo(IssueSeverity.WARNING);
		assertThat(issue.getCardId()).isEqualTo(99L);
		assertThat(result.getValidationStatus()).isEqualTo(ValidationStatus.UNKNOWN);
	}

	@Test
	@DisplayName("Should reject a companion that also appears in the deck")
	void shouldRejectCompanionPresentInDeck() {
		this.deck.setCompanionCardId(99L);
		final CardEntity companion = card(99L, "Custom Companion", "Creature");
		companion.setKeywords(List.of("Companion"));

		given(baseFormat(), List.of(entry(10L, 99L, 1, "main")), List.of(companion),
				List.of(legality(99L, FORMAT_ID, "legal")));

		final DeckIssue issue = singleIssue(this.deckValidationService.evaluate(DECK_ID));
		assertThat(issue.getCode()).isEqualTo(DeckIssueCode.COMPANION_RULE_VIOLATION);
		assertThat(issue.getCardId()).isEqualTo(99L);
		assertThat(issue.getDeckContentId()).isEqualTo(10L);
		assertThat(issue.getMessage()).contains("both the companion and a card in the deck");
	}

	@Test
	@DisplayName("Should match another printing by oracle identity")
	void shouldRejectCompanionPrintingByOracleIdentity() {
		this.deck.setCompanionCardId(99L);
		final UUID oracleId = UUID.randomUUID();
		final CardEntity companion = card(99L, "Custom Companion", "Creature");
		companion.setKeywords(List.of("Companion"));
		companion.setOracleId(oracleId);
		final CardEntity printing = card(1L, "Custom Companion", "Creature");
		printing.setOracleId(oracleId);

		given(baseFormat(), List.of(entry(10L, 1L, 1, "sideboard")), List.of(companion, printing),
				List.of(legality(1L, FORMAT_ID, "legal")));

		final DeckIssue issue = singleIssue(this.deckValidationService.evaluate(DECK_ID));
		assertThat(issue.getCode()).isEqualTo(DeckIssueCode.COMPANION_RULE_VIOLATION);
		assertThat(issue.getCardId()).isEqualTo(1L);
		assertThat(issue.getSection()).isEqualTo("sideboard");
	}

	private static CardEntity customCompanion(long id, String colorIdentity) {
		final CardEntity companion = card(id, "Custom Companion", "Creature");
		companion.setKeywords(List.of("Companion"));
		companion.setColorIdentity(colorIdentity);
		return companion;
	}

	@Test
	@DisplayName("Should reject a commander companion outside the color identity")
	void shouldRejectCommanderCompanionColorIdentity() {
		this.deck.setCompanionCardId(99L);
		final CardEntity commander = commanderCard(1L, "Legend", "Legendary Creature - Human", null, "W");
		final CardEntity companion = customCompanion(99L, "U");

		givenCommanders(commanderFormat(), List.of(entry(10L, 1L, 1, "main")), List.of(commander, companion),
				List.of(legality(1L, FORMAT_ID, "legal")), 1L);

		final DeckIssue issue = singleIssue(this.deckValidationService.evaluate(DECK_ID));
		assertThat(issue.getCode()).isEqualTo(DeckIssueCode.COMPANION_RULE_VIOLATION);
		assertThat(issue.getCardId()).isEqualTo(99L);
		assertThat(issue.getMessage()).contains("color identity").contains("outside the commander identity");
	}

	@Test
	@DisplayName("Should accept a commander companion inside the color identity")
	void shouldAcceptCommanderCompanionInsideColorIdentity() {
		this.deck.setCompanionCardId(99L);
		final CardEntity commander = commanderCard(1L, "Legend", "Legendary Creature - Human", null, "W");
		final CardEntity companion = customCompanion(99L, "W");

		givenCommanders(commanderFormat(), List.of(entry(10L, 1L, 1, "main")), List.of(commander, companion),
				List.of(legality(1L, FORMAT_ID, "legal")), 1L);

		assertThat(this.deckValidationService.evaluate(DECK_ID).getIssues()).isEmpty();
	}

	@Test
	@DisplayName("Should skip companion color checks when no commander is declared")
	void shouldSkipCompanionColorCheckWithoutCommander() {
		this.deck.setCompanionCardId(99L);
		final CardEntity companion = customCompanion(99L, "U");

		givenCommanders(commanderFormat(), List.of(), List.of(companion), List.of());

		final DeckIssue issue = singleIssue(this.deckValidationService.evaluate(DECK_ID));
		assertThat(issue.getCode()).isEqualTo(DeckIssueCode.MISSING_COMMANDER);
	}

	@Test
	@DisplayName("Should ban Lutri as a Commander companion explicitly")
	void shouldRejectLutriCompanionInCommander() {
		this.deck.setCompanionCardId(99L);
		final CardEntity commander = commanderCard(1L, "Legend", "Legendary Creature - Human", null, "W");
		final CardEntity lutri = card(99L, "Lutri, the Spellchaser", "Creature");

		givenCommanders(commanderFormat(), List.of(entry(10L, 1L, 1, "main")), List.of(commander, lutri),
				List.of(legality(1L, FORMAT_ID, "legal")), 1L);

		final DeckIssue issue = singleIssue(this.deckValidationService.evaluate(DECK_ID));
		assertThat(issue.getCode()).isEqualTo(DeckIssueCode.COMPANION_RULE_VIOLATION);
		assertThat(issue.getCardId()).isEqualTo(99L);
		assertThat(issue.getMessage()).contains("banned in Commander");
	}

	@Test
	@DisplayName("Should reject repeated instant and sorcery names under Lutri")
	void shouldRejectLutriDuplicateCardNames() {
		this.deck.setCompanionCardId(99L);
		final CardEntity lutri = card(99L, "Lutri, the Spellchaser", "Creature");
		final CardEntity bolt = card(1L, "Lightning Bolt", "Instant");
		final CardEntity boltPrinting = card(2L, "Lightning Bolt", "Instant");

		given(baseFormat(),
				List.of(entry(10L, 1L, 1, "main"), entry(11L, 2L, 1, "main")),
				List.of(lutri, bolt, boltPrinting),
				List.of(legality(1L, FORMAT_ID, "legal"), legality(2L, FORMAT_ID, "legal")));

		final DeckIssue issue = singleIssue(this.deckValidationService.evaluate(DECK_ID));
		assertThat(issue.getCode()).isEqualTo(DeckIssueCode.COMPANION_RULE_VIOLATION);
		assertThat(issue.getCardId()).isEqualTo(2L);
		assertThat(issue.getDeckContentId()).isEqualTo(11L);
		assertThat(issue.getMessage()).contains("Lutri").contains("different name");
	}

	@Test
	@DisplayName("Should reject repeated copies of one instant under Lutri and ignore other cards")
	void shouldRejectLutriRepeatedInstantQuantity() {
		this.deck.setCompanionCardId(99L);
		final CardEntity lutri = card(99L, "Lutri, the Spellchaser", "Creature");
		final CardEntity bolt = card(1L, "Lightning Bolt", "Instant");
		final CardEntity creature = card(2L, "Grizzly Bears", "Creature");
		creature.setCardText("Vanilla.");

		given(baseFormat(),
				List.of(entry(10L, 2L, 2, "main"), entry(11L, 1L, 2, "main")),
				List.of(lutri, bolt, creature),
				List.of(legality(1L, FORMAT_ID, "legal"), legality(2L, FORMAT_ID, "legal")));

		final DeckIssue issue = singleIssue(this.deckValidationService.evaluate(DECK_ID));
		assertThat(issue.getCode()).isEqualTo(DeckIssueCode.COMPANION_RULE_VIOLATION);
		assertThat(issue.getCardId()).isEqualTo(1L);
		assertThat(issue.getMessage()).contains("Lutri");
	}

	@Test
	@DisplayName("Should accept unique instants and sorceries under Lutri")
	void shouldAcceptLutriUniqueNames() {
		this.deck.setCompanionCardId(99L);
		final CardEntity lutri = card(99L, "Lutri, the Spellchaser", "Creature");
		final CardEntity bolt = card(1L, "Lightning Bolt", "Instant");
		final CardEntity sorcery = card(2L, "Ponder", "Sorcery");
		final CardEntity creature = card(3L, "Grizzly Bears", "Creature");
		final CardEntity nameless = card(4L, null, "Instant");

		given(baseFormat(),
				List.of(entry(10L, 1L, 1, "main"), entry(11L, 2L, 1, "main"), entry(12L, 3L, 2, "main"),
						entry(13L, 4L, 1, "main")),
				List.of(lutri, bolt, sorcery, creature, nameless),
				List.of(legality(1L, FORMAT_ID, "legal"), legality(2L, FORMAT_ID, "legal"),
						legality(3L, FORMAT_ID, "legal"), legality(4L, FORMAT_ID, "legal")));

		assertThat(this.deckValidationService.evaluate(DECK_ID).getIssues()).isEmpty();
	}

	@Test
	@DisplayName("Should ignore a companion in the maybeboard when checking deck membership")
	void shouldIgnoreCompanionIdentityInMaybeboard() {
		this.deck.setCompanionCardId(99L);
		final CardEntity companion = customCompanion(99L, null);
		final CardEntity bolt = card(1L, "Lightning Bolt", "Instant");

		given(baseFormat(), List.of(entry(10L, 1L, 1, "maybeboard")), List.of(companion, bolt),
				List.of(legality(1L, FORMAT_ID, "legal")));

		assertThat(this.deckValidationService.evaluate(DECK_ID).getIssues()).isEmpty();
	}

	@Test
	@DisplayName("Should skip companion color checks when the declared commander card is missing")
	void shouldSkipCompanionColorWhenCommanderCardMissing() {
		this.deck.setCompanionCardId(99L);
		final CardEntity companion = customCompanion(99L, "U");

		givenCommanders(commanderFormat(), List.of(), List.of(companion), List.of(), 77L);

		final DeckIssue issue = singleIssue(this.deckValidationService.evaluate(DECK_ID));
		assertThat(issue.getCode()).isEqualTo(DeckIssueCode.INVALID_COMMANDER);
	}

	@Test
	@DisplayName("Should ignore missing card rows under Lutri")
	void shouldIgnoreMissingCardRowsUnderLutri() {
		this.deck.setCompanionCardId(99L);
		final CardEntity lutri = card(99L, "Lutri, the Spellchaser", "Creature");

		given(baseFormat(), List.of(entry(10L, 90L, 1, "main")), List.of(lutri), List.of());

		assertThat(this.deckValidationService.evaluate(DECK_ID).getIssues()).isEmpty();
	}

	@Test
	@DisplayName("Should ignore non-instant rows and blank names under Lutri")
	void shouldIgnoreNonInstantsAndBlankNamesUnderLutri() {
		this.deck.setCompanionCardId(99L);
		final CardEntity lutri = card(99L, "Lutri, the Spellchaser", "Creature");
		final CardEntity typeless = card(1L, "Typeless", null);
		final CardEntity blank = card(2L, "   ", "Instant");

		given(baseFormat(), List.of(entry(10L, 1L, 1, "main"), entry(11L, 2L, 1, "main")),
				List.of(lutri, typeless, blank),
				List.of(legality(1L, FORMAT_ID, "legal"), legality(2L, FORMAT_ID, "legal")));

		assertThat(this.deckValidationService.evaluate(DECK_ID).getIssues()).isEmpty();
	}

	@Test
	@DisplayName("Should accept Yorion when the exact maximum still allows min plus twenty")
	void shouldAcceptYorionWhenMaxAllowsRequiredSize() {
		this.deck.setCompanionCardId(99L);
		final FormatEntity format = format(FORMAT_ID, 60, 80, 15, 4, false, true);
		final CardEntity mountain = card(1L, "Mountain", "Land");
		mountain.setIsBasicLand(true);
		final CardEntity yorion = card(99L, "Yorion, Sky Nomad", "Creature");

		given(format, List.of(entry(10L, 1L, 80, "main")), List.of(mountain, yorion),
				List.of(legality(1L, FORMAT_ID, "legal")));

		assertThat(this.deckValidationService.evaluate(DECK_ID).getIssues()).isEmpty();
	}

	@Test
	@DisplayName("Should report Yorion when the format max is below min plus twenty")
	void shouldRejectYorionWhenFormatMaxIsTooSmall() {
		this.deck.setCompanionCardId(99L);
		final FormatEntity commander = commanderFormat().toBuilder().minDeckSize(100).maxDeckSize(100).build();
		final CardEntity legend = commanderCard(1L, "Legend", "Legendary Creature - Human", null, "W");
		final CardEntity mountain = card(2L, "Mountain", "Land");
		mountain.setIsBasicLand(true);
		final CardEntity yorion = card(99L, "Yorion, Sky Nomad", "Creature");

		givenCommanders(commander,
				List.of(entry(10L, 1L, 1, "main"), entry(11L, 2L, 99, "main")),
				List.of(legend, mountain, yorion),
				List.of(legality(1L, FORMAT_ID, "legal"), legality(2L, FORMAT_ID, "legal")), 1L);

		final DeckIssue issue = singleIssue(this.deckValidationService.evaluate(DECK_ID));
		assertThat(issue.getCode()).isEqualTo(DeckIssueCode.COMPANION_RULE_VIOLATION);
		assertThat(issue.getMessage()).contains("Yorion").contains("at most 100").contains("120");
	}

	// ==================== ERRORS AND QUERIES ====================

	@Test
	@DisplayName("Should throw when the deck does not exist")
	void shouldThrowWhenDeckDoesNotExist() {
		when(this.deckRepository.findById(9L)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> this.deckValidationService.evaluate(9L))
				.isInstanceOf(DeckNotFoundException.class);
	}

	@Test
	@DisplayName("Should throw when the deck's format does not exist")
	void shouldThrowWhenFormatDoesNotExist() {
		when(this.deckRepository.findById(DECK_ID)).thenReturn(Optional.of(this.deck));
		when(this.formatRepository.findById(FORMAT_ID)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> this.deckValidationService.evaluate(DECK_ID))
				.isInstanceOf(FormatNotFoundException.class);
	}

	// ==================== REMOVAL INTEGRITY ====================

	// ==================== EDGE CASES ====================

	@Test
	@DisplayName("Should throw when the deck has no format")
	void shouldThrowWhenDeckHasNoFormat() {
		this.deck.setFormatId(null);
		when(this.deckRepository.findById(DECK_ID)).thenReturn(Optional.of(this.deck));

		assertThatThrownBy(() -> this.deckValidationService.evaluate(DECK_ID))
				.isInstanceOf(InvalidDeckCompositionException.class)
				.hasMessageContaining("Deck format is not specified");
	}

	@Test
	@DisplayName("Should ignore rows whose card is no longer loaded")
	void shouldIgnoreEntriesWithoutCard() {
		final CardEntity bolt = card(1L, "Lightning Bolt", "Instant");
		given(baseFormat(), List.of(entry(10L, 1L, 4, "main"), entry(11L, 90L, 4, "main")), List.of(bolt),
				List.of(legality(1L, FORMAT_ID, "legal")));

		final DeckValidationResult result = this.deckValidationService.evaluate(DECK_ID);

		assertThat(result.getIssues()).isEmpty();
		assertThat(result.getValidationStatus()).isEqualTo(ValidationStatus.LEGAL);
	}

	@Test
	@DisplayName("Should keep the first legality row when the database returns duplicates")
	void shouldKeepFirstLegalityRow() {
		final CardEntity bolt = card(1L, "Lightning Bolt", "Instant");
		given(baseFormat(), List.of(entry(10L, 1L, 1, "main")), List.of(bolt),
				List.of(legality(1L, FORMAT_ID, "legal"), legality(1L, FORMAT_ID, "banned")));

		final DeckValidationResult result = this.deckValidationService.evaluate(DECK_ID);

		assertThat(result.getIssues()).isEmpty();
	}

	@Test
	@DisplayName("Should report an orphan companion without failing validation")
	void shouldReportMissingCompanion() {
		this.deck.setCompanionCardId(99L);
		final CardEntity bolt = card(1L, "Lightning Bolt", "Instant");
		when(this.deckRepository.findById(DECK_ID)).thenReturn(Optional.of(this.deck));
		when(this.formatRepository.findById(FORMAT_ID)).thenReturn(Optional.of(baseFormat()));
		when(this.cardInDeckRepository.findByDeckId(DECK_ID)).thenReturn(List.of(entry(10L, 1L, 1, "main")));
		when(this.cardRepository.findAllById(any())).thenReturn(List.of(bolt));
		when(this.cardLegalityRepository.findByFormatIdAndCardIdIn(eq(FORMAT_ID), any()))
				.thenReturn(List.of(legality(1L, FORMAT_ID, "legal")));
		when(this.cardRepository.findById(99L)).thenReturn(Optional.empty());

		final DeckValidationResult result = this.deckValidationService.evaluate(DECK_ID);

		final DeckIssue issue = singleIssue(result);
		assertThat(issue.getCode()).isEqualTo(DeckIssueCode.COMPANION_RULE_VIOLATION);
		assertThat(issue.getCardId()).isEqualTo(99L);
		assertThat(issue.getMessage()).contains("does not exist");
		assertThat(result.getValidationStatus()).isEqualTo(ValidationStatus.ILLEGAL);
	}

	@Test
	@DisplayName("Should ignore companion rows whose card is no longer loaded")
	void shouldIgnoreCompanionEntriesWithoutCard() {
		this.deck.setCompanionCardId(99L);
		final CardEntity companion = card(99L, "Test Companion", "Creature");
		companion.setKeywords(List.of("Companion"));
		final CardEntity bolt = card(1L, "Lightning Bolt", "Instant");
		given(baseFormat(), List.of(entry(10L, 1L, 1, "main"), entry(11L, 90L, 1, "main")),
				List.of(companion, bolt), List.of(legality(1L, FORMAT_ID, "legal")));

		final DeckValidationResult result = this.deckValidationService.evaluate(DECK_ID);

		assertThat(result.getIssues()).isEmpty();
	}

	@Test
	@DisplayName("Should ignore lands and typeless cards when grouping Umori types")
	void shouldIgnoreLandsUnderUmori() {
		this.deck.setCompanionCardId(99L);
		final CardEntity umori = card(99L, "Umori, the Collector", "Creature");
		final CardEntity beast = card(1L, "Beast", "Creature");
		final CardEntity forest = card(2L, "Forest", "Land");
		forest.setIsBasicLand(true);
		final CardEntity typeless = card(3L, "Typeless", null);
		typeless.setCardType(null);

		given(baseFormat(),
				List.of(entry(10L, 1L, 1, "main"), entry(11L, 2L, 1, "main"), entry(12L, 3L, 1, "main"),
						entry(13L, 90L, 1, "main")),
				List.of(umori, beast, forest, typeless),
				List.of(legality(1L, FORMAT_ID, "legal"), legality(2L, FORMAT_ID, "legal"),
						legality(3L, FORMAT_ID, "legal")));

		final DeckValidationResult result = this.deckValidationService.evaluate(DECK_ID);

		assertThat(result.getIssues()).isEmpty();
	}

	@Test
	@DisplayName("Should accept every activated-ability shape Zirda recognises")
	void shouldAcceptActivatedAbilities() {
		this.deck.setCompanionCardId(99L);
		final CardEntity zirda = card(99L, "Zirda, the Dawnwaker", "Creature");
		final CardEntity manaRock = card(1L, "Mana Rock", "Artifact");
		manaRock.setCardText("{T}: Add {G}.");
		final CardEntity tapAbility = card(2L, "Tap Ability", "Creature");
		tapAbility.setCardText("Tap: Draw a card.");
		final CardEntity numericCost = card(3L, "Numeric Cost", "Artifact");
		numericCost.setCardText("2: Draw a card.");
		final CardEntity sacOutlet = card(4L, "Sac Outlet", "Creature");
		sacOutlet.setCardText("Sacrifice this creature: Add {B}.");
		final CardEntity discardOutlet = card(5L, "Discard Outlet", "Creature");
		discardOutlet.setCardText("Discard a card: Draw a card.");
		final CardEntity exileOutlet = card(6L, "Exile Outlet", "Artifact");
		exileOutlet.setCardText("Exile a card from your graveyard: Draw a card.");
		final CardEntity returnOutlet = card(7L, "Return Outlet", "Creature");
		returnOutlet.setCardText("Return this creature to its owner's hand: Draw a card.");
		final CardEntity payOutlet = card(8L, "Pay Outlet", "Creature");
		payOutlet.setCardText("Pay life: Draw a card.");
		final CardEntity removeOutlet = card(9L, "Remove Outlet", "Artifact");
		removeOutlet.setCardText("Remove a counter: Draw a card.");
		final CardEntity untapOutlet = card(10L, "Untap Outlet", "Creature");
		untapOutlet.setCardText("Untap this creature: Draw a card.");
		final CardEntity counterspell = card(11L, "Counterspell", "Instant");
		counterspell.setCardText("Counter target spell.");

		given(baseFormat(),
				List.of(entry(20L, 1L, 1, "main"), entry(21L, 2L, 1, "main"), entry(22L, 3L, 1, "main"),
						entry(23L, 4L, 1, "main"), entry(24L, 5L, 1, "main"), entry(25L, 6L, 1, "main"),
						entry(26L, 7L, 1, "main"), entry(27L, 8L, 1, "main"), entry(28L, 9L, 1, "main"),
						entry(29L, 10L, 1, "main"), entry(30L, 11L, 1, "main"), entry(31L, 90L, 1, "main")),
				List.of(zirda, manaRock, tapAbility, numericCost, sacOutlet, discardOutlet, exileOutlet, returnOutlet,
						payOutlet, removeOutlet, untapOutlet, counterspell),
				legalitiesFor(11));

		final DeckValidationResult result = this.deckValidationService.evaluate(DECK_ID);

		assertThat(result.getIssues()).isEmpty();
	}

	@Test
	@DisplayName("Should flag permanents without an activated ability")
	void shouldFlagPermanentsWithoutActivatedAbility() {
		this.deck.setCompanionCardId(99L);
		final CardEntity zirda = card(99L, "Zirda, the Dawnwaker", "Creature");
		final CardEntity vanilla = card(1L, "Vanilla", "Artifact");
		vanilla.setCardText("This artifact does nothing.");
		final CardEntity noText = card(2L, "No Text", "Creature");
		noText.setCardText(null);
		final CardEntity colonAtStart = card(3L, "Colon At Start", "Creature");
		colonAtStart.setCardText(": no cost.");
		final CardEntity notACost = card(4L, "Not A Cost", "Creature");
		notACost.setCardText("Flying: this does nothing.");

		given(baseFormat(),
				List.of(entry(20L, 1L, 1, "main"), entry(21L, 2L, 1, "main"), entry(22L, 3L, 1, "main"),
						entry(23L, 4L, 1, "main")),
				List.of(zirda, vanilla, noText, colonAtStart, notACost), legalitiesFor(4));

		final DeckValidationResult result = this.deckValidationService.evaluate(DECK_ID);

		assertThat(result.getIssues()).hasSize(4);
		assertThat(result.getIssues()).allMatch(issue -> issue.getCode() == DeckIssueCode.COMPANION_RULE_VIOLATION);
		assertThat(result.getIssues()).extracting(DeckIssue::getCardId).containsExactly(1L, 2L, 3L, 4L);
	}

	@Test
	@DisplayName("Should accept a Yorion deck with the extra twenty cards")
	void shouldAcceptYorionDeckWithEnoughCards() {
		this.deck.setCompanionCardId(99L);
		final CardEntity yorion = card(99L, "Yorion, Sky Nomad", "Creature");
		final CardEntity mountain = card(1L, "Mountain", "Land");
		mountain.setIsBasicLand(true);

		given(format(FORMAT_ID, 60, null, null, 4, false, true), List.of(entry(10L, 1L, 80, "main")),
				List.of(yorion, mountain), List.of(legality(1L, FORMAT_ID, "legal")));

		assertThat(this.deckValidationService.evaluate(DECK_ID).getIssues()).isEmpty();
	}

	@Test
	@DisplayName("Should skip companion rules when the companion has no name")
	void shouldSkipUnnamedCompanion() {
		this.deck.setCompanionCardId(99L);
		final CardEntity companion = card(99L, null, "Creature");
		companion.setKeywords(List.of("Companion"));
		final CardEntity bolt = card(1L, "Lightning Bolt", "Instant");

		given(baseFormat(), List.of(entry(10L, 1L, 1, "main")), List.of(companion, bolt),
				List.of(legality(1L, FORMAT_ID, "legal")));

		assertThat(this.deckValidationService.evaluate(DECK_ID).getIssues()).isEmpty();
	}

	// ==================== COMMANDER ====================

	@Test
	@DisplayName("Should require a commander when the format needs one")
	void shouldRequireCommander() {
		final CardEntity legend = commanderCard(1L, "Legend", "Legendary Creature — Human", null, "W");
		this.givenCommanders(commanderFormat(), List.of(entry(10L, 1L, 1, "main")), List.of(legend),
				List.of(legality(1L, FORMAT_ID, "legal")));

		final DeckValidationResult result = this.deckValidationService.evaluate(DECK_ID);

		final DeckIssue issue = singleIssue(result);
		assertThat(issue.getCode()).isEqualTo(DeckIssueCode.MISSING_COMMANDER);
		assertThat(issue.getSeverity()).isEqualTo(IssueSeverity.ERROR);
		assertThat(issue.getCardId()).isNull();
		assertThat(result.getValidationStatus()).isEqualTo(ValidationStatus.ILLEGAL);
	}

	@Test
	@DisplayName("Should reject more than two commanders")
	void shouldRejectMoreThanTwoCommanders() {
		final List<CardEntity> cards = List.of(
				commanderCard(1L, "One", "Legendary Creature — Human", null, "W"),
				commanderCard(2L, "Two", "Legendary Creature — Human", null, "U"),
				commanderCard(3L, "Three", "Legendary Creature — Human", null, "B"));
		this.givenCommanders(commanderFormat(),
				List.of(entry(10L, 1L, 1, "main"), entry(11L, 2L, 1, "main"), entry(12L, 3L, 1, "main")), cards,
				legalitiesFor(3), 1L, 2L, 3L);

		final DeckValidationResult result = this.deckValidationService.evaluate(DECK_ID);

		assertThat(singleIssue(result).getCode()).isEqualTo(DeckIssueCode.TOO_MANY_COMMANDERS);
	}

	@Test
	@DisplayName("Should reject a commander that is not in the main deck")
	void shouldRejectCommanderOutsideMain() {
		final CardEntity legend = commanderCard(1L, "Legend", "Legendary Creature — Human", null, "W");
		this.givenCommanders(commanderFormat(), List.of(entry(10L, 1L, 1, "sideboard")), List.of(legend),
				List.of(legality(1L, FORMAT_ID, "legal")), 1L);

		final DeckValidationResult result = this.deckValidationService.evaluate(DECK_ID);

		final DeckIssue issue = singleIssue(result);
		assertThat(issue.getCode()).isEqualTo(DeckIssueCode.INVALID_COMMANDER);
		assertThat(issue.getMessage()).contains("must be in the main deck");
		assertThat(issue.getSection()).isEqualTo("main");
	}

	@Test
	@DisplayName("Should reject a commander that does not exist in the deck")
	void shouldRejectUnknownCommander() {
		this.givenCommanders(commanderFormat(), List.of(), List.of(), List.of(), 99L);

		final DeckValidationResult result = this.deckValidationService.evaluate(DECK_ID);

		final DeckIssue issue = singleIssue(result);
		assertThat(issue.getCode()).isEqualTo(DeckIssueCode.INVALID_COMMANDER);
		assertThat(issue.getMessage()).contains("does not exist");
	}

	@Test
	@DisplayName("Should reject a card that cannot be a commander")
	void shouldRejectNonCommander() {
		final CardEntity bears = commanderCard(1L, "Grizzly Bears", "Creature — Bear", null, "G");
		this.givenCommanders(commanderFormat(), List.of(entry(10L, 1L, 1, "main")), List.of(bears),
				List.of(legality(1L, FORMAT_ID, "legal")), 1L);

		final DeckValidationResult result = this.deckValidationService.evaluate(DECK_ID);

		final DeckIssue issue = singleIssue(result);
		assertThat(issue.getCode()).isEqualTo(DeckIssueCode.INVALID_COMMANDER);
		assertThat(issue.getMessage()).contains("cannot be a commander");
	}

	@Test
	@DisplayName("Should accept a legendary creature as commander")
	void shouldAcceptLegendaryCommander() {
		final CardEntity legend = commanderCard(1L, "Legend", "Legendary Creature — Human", null, "W");
		this.givenCommanders(commanderFormat(), List.of(entry(10L, 1L, 1, "main")), List.of(legend),
				List.of(legality(1L, FORMAT_ID, "legal")), 1L);

		final DeckValidationResult result = this.deckValidationService.evaluate(DECK_ID);

		assertThat(result.getIssues()).isEmpty();
		assertThat(result.getValidationStatus()).isEqualTo(ValidationStatus.LEGAL);
	}

	@Test
	@DisplayName("Should accept a card that says it can be the commander")
	void shouldAcceptCardThatSaysItCanBeCommander() {
		final CardEntity teferi = commanderCard(1L, "Teferi, Temporal Archmage",
				"Legendary Planeswalker — Teferi", "Teferi, Temporal Archmage can be your commander.", "U");
		this.givenCommanders(commanderFormat(), List.of(entry(10L, 1L, 1, "main")), List.of(teferi),
				List.of(legality(1L, FORMAT_ID, "legal")), 1L);

		assertThat(this.deckValidationService.evaluate(DECK_ID).getIssues()).isEmpty();
	}

	@Test
	@DisplayName("Should accept a Partner with pair")
	void shouldAcceptPartnerWithPair() {
		final CardEntity krav = commanderCard(1L, "Krav, the Unredeemed", "Legendary Creature — Demon",
				"Partner with Regna, the Redeemer", "B");
		final CardEntity regna = commanderCard(2L, "Regna, the Redeemer", "Legendary Creature — Angel",
				"Partner with Krav, the Unredeemed", "W");
		this.givenCommanders(commanderFormat(), List.of(entry(10L, 1L, 1, "main"), entry(11L, 2L, 1, "main")),
				List.of(krav, regna), legalitiesFor(2), 1L, 2L);

		assertThat(this.deckValidationService.evaluate(DECK_ID).getIssues()).isEmpty();
	}

	@Test
	@DisplayName("Should reject a Partner with pair whose names do not match")
	void shouldRejectPartnerWithMismatch() {
		final CardEntity krav = commanderCard(1L, "Krav, the Unredeemed", "Legendary Creature — Demon",
				"Partner with Someone Else", "B");
		final CardEntity regna = commanderCard(2L, "Regna, the Redeemer", "Legendary Creature — Angel",
				"Partner with Krav, the Unredeemed", "W");
		this.givenCommanders(commanderFormat(), List.of(entry(10L, 1L, 1, "main"), entry(11L, 2L, 1, "main")),
				List.of(krav, regna), legalitiesFor(2), 1L, 2L);

		assertThat(singleIssue(this.deckValidationService.evaluate(DECK_ID)).getCode())
			.isEqualTo(DeckIssueCode.INVALID_COMMANDER_PAIR);
	}

	@Test
	@DisplayName("Should accept generic partners")
	void shouldAcceptGenericPartners() {
		final CardEntity first = commanderCard(1L, "Thrasios, Triton Hero", "Legendary Creature — Human", "Partner",
				"G");
		final CardEntity second = commanderCard(2L, "Tymna the Weaver", "Legendary Creature — Human Cleric",
				"Partner", "W");
		this.givenCommanders(commanderFormat(), List.of(entry(10L, 1L, 1, "main"), entry(11L, 2L, 1, "main")),
				List.of(first, second), legalitiesFor(2), 1L, 2L);

		assertThat(this.deckValidationService.evaluate(DECK_ID).getIssues()).isEmpty();
	}

	@Test
	@DisplayName("Should accept Friends forever")
	void shouldAcceptFriendsForever() {
		final CardEntity first = commanderCard(1L, "Will, Scion of Peace", "Legendary Creature — Human",
				"Friends forever", "W");
		final CardEntity second = commanderCard(2L, "Rowan, Scion of War", "Legendary Creature — Human Wizard",
				"Friends forever", "B");
		this.givenCommanders(commanderFormat(), List.of(entry(10L, 1L, 1, "main"), entry(11L, 2L, 1, "main")),
				List.of(first, second), legalitiesFor(2), 1L, 2L);

		assertThat(this.deckValidationService.evaluate(DECK_ID).getIssues()).isEmpty();
	}

	@Test
	@DisplayName("Should accept Choose a Background with a Background")
	void shouldAcceptBackgroundPair() {
		final CardEntity commander = commanderCard(1L, "Burakos, Party Leader", "Legendary Creature — Orc",
				"Choose a Background", "B");
		final CardEntity background = commanderCard(2L, "Folk Hero", "Legendary Enchantment — Background", null, "W",
				"Background");
		this.givenCommanders(commanderFormat(), List.of(entry(10L, 1L, 1, "main"), entry(11L, 2L, 1, "main")),
				List.of(commander, background), legalitiesFor(2), 1L, 2L);

		assertThat(this.deckValidationService.evaluate(DECK_ID).getIssues()).isEmpty();
	}

	@Test
	@DisplayName("Should accept Doctor's companion with a Doctor")
	void shouldAcceptDoctorsCompanionPair() {
		final CardEntity companion = commanderCard(1L, "Clara Oswald", "Legendary Creature — Human",
				"Doctor's companion", "U");
		final CardEntity doctor = commanderCard(2L, "The Fourth Doctor", "Legendary Creature — Time Lord", null, "R",
				"Time Lord", "Doctor");
		this.givenCommanders(commanderFormat(), List.of(entry(10L, 1L, 1, "main"), entry(11L, 2L, 1, "main")),
				List.of(companion, doctor), legalitiesFor(2), 1L, 2L);

		assertThat(this.deckValidationService.evaluate(DECK_ID).getIssues()).isEmpty();
	}

	@Test
	@DisplayName("Should reject two legends without a pairing mechanic")
	void shouldRejectPairWithoutMechanic() {
		final CardEntity first = commanderCard(1L, "Legend One", "Legendary Creature — Human", null, "W");
		final CardEntity second = commanderCard(2L, "Legend Two", "Legendary Creature — Elf", null, "G");
		this.givenCommanders(commanderFormat(), List.of(entry(10L, 1L, 1, "main"), entry(11L, 2L, 1, "main")),
				List.of(first, second), legalitiesFor(2), 1L, 2L);

		assertThat(singleIssue(this.deckValidationService.evaluate(DECK_ID)).getCode())
			.isEqualTo(DeckIssueCode.INVALID_COMMANDER_PAIR);
	}

	@Test
	@DisplayName("Should reject a Background declared alone")
	void shouldRejectBackgroundAlone() {
		final CardEntity background = commanderCard(1L, "Folk Hero", "Legendary Enchantment — Background", null, "W",
				"Background");
		this.givenCommanders(commanderFormat(), List.of(entry(10L, 1L, 1, "main")), List.of(background),
				List.of(legality(1L, FORMAT_ID, "legal")), 1L);

		final DeckIssue issue = singleIssue(this.deckValidationService.evaluate(DECK_ID));
		assertThat(issue.getCode()).isEqualTo(DeckIssueCode.INVALID_COMMANDER);
		assertThat(issue.getMessage()).contains("Background");
	}

	@Test
	@DisplayName("Should reject a Doctor's companion paired with a non-legendary Doctor")
	void shouldRejectPairWithIneligibleDoctor() {
		final CardEntity companion = commanderCard(1L, "Clara Oswald", "Legendary Creature — Human",
				"Doctor's companion", "U");
		final CardEntity doctor = commanderCard(2L, "Not Legendary Doctor", "Creature — Doctor", null, "R", "Doctor");
		this.givenCommanders(commanderFormat(), List.of(entry(10L, 1L, 1, "main"), entry(11L, 2L, 1, "main")),
				List.of(companion, doctor), legalitiesFor(2), 1L, 2L);

		final DeckIssue issue = singleIssue(this.deckValidationService.evaluate(DECK_ID));
		assertThat(issue.getCode()).isEqualTo(DeckIssueCode.INVALID_COMMANDER);
		assertThat(issue.getCardId()).isEqualTo(2L);
	}

	@Test
	@DisplayName("Should flag a banned commander with its own code")
	void shouldFlagBannedCommander() {
		final CardEntity legend = commanderCard(1L, "Banned Legend", "Legendary Creature — Human", null, "W");
		this.givenCommanders(commanderFormat(), List.of(entry(10L, 1L, 1, "main")), List.of(legend),
				List.of(legality(1L, FORMAT_ID, "banned")), 1L);

		final DeckValidationResult result = this.deckValidationService.evaluate(DECK_ID);

		assertThat(result.getIssues()).extracting(DeckIssue::getCode)
			.containsExactly(DeckIssueCode.COMMANDER_NOT_LEGAL);
	}

	@Test
	@DisplayName("Should warn when the commander has no legality row")
	void shouldWarnUnknownCommanderLegality() {
		final CardEntity legend = commanderCard(1L, "Unimported Legend", "Legendary Creature — Human", null, "W");
		this.givenCommanders(commanderFormat(), List.of(entry(10L, 1L, 1, "main")), List.of(legend), List.of(), 1L);

		final DeckValidationResult result = this.deckValidationService.evaluate(DECK_ID);

		assertThat(singleIssue(result).getCode()).isEqualTo(DeckIssueCode.LEGALITY_UNKNOWN);
		assertThat(result.getValidationStatus()).isEqualTo(ValidationStatus.UNKNOWN);
	}

	@Test
	@DisplayName("Should flag a card outside the commander color identity")
	void shouldFlagOffColorCard() {
		final CardEntity commander = commanderCard(1L, "Mono White Legend", "Legendary Creature — Human", null, "W");
		final CardEntity offColor = commanderCard(2L, "Blue Spell", "Instant", null, "U");
		this.givenCommanders(commanderFormat(), List.of(entry(10L, 1L, 1, "main"), entry(11L, 2L, 1, "main")),
				List.of(commander, offColor), legalitiesFor(2), 1L);

		final DeckIssue issue = singleIssue(this.deckValidationService.evaluate(DECK_ID));
		assertThat(issue.getCode()).isEqualTo(DeckIssueCode.COLOR_IDENTITY_VIOLATION);
		assertThat(issue.getCardId()).isEqualTo(2L);
		assertThat(issue.getDeckContentId()).isEqualTo(11L);
		assertThat(issue.getSection()).isEqualTo("main");
	}

	@Test
	@DisplayName("Should check the sideboard but ignore the maybeboard for color identity")
	void shouldCheckSideboardColorIdentityOnly() {
		final CardEntity commander = commanderCard(1L, "Mono White Legend", "Legendary Creature — Human", null, "W");
		final CardEntity sideboardCard = commanderCard(2L, "Blue Sideboard", "Instant", null, "U");
		final CardEntity maybeCard = commanderCard(3L, "Blue Maybe", "Instant", null, "U");
		this.givenCommanders(commanderFormat(),
				List.of(entry(10L, 1L, 1, "main"), entry(11L, 2L, 1, "sideboard"), entry(12L, 3L, 1, "maybeboard")),
				List.of(commander, sideboardCard, maybeCard), legalitiesFor(3), 1L);

		final DeckIssue issue = singleIssue(this.deckValidationService.evaluate(DECK_ID));
		assertThat(issue.getCode()).isEqualTo(DeckIssueCode.COLOR_IDENTITY_VIOLATION);
		assertThat(issue.getSection()).isEqualTo("sideboard");
	}

	@Test
	@DisplayName("Should skip deck rows whose card is missing")
	void shouldSkipMissingCardRows() {
		final CardEntity commander = commanderCard(1L, "Legend", "Legendary Creature — Human", null, "W");
		this.givenCommanders(commanderFormat(), List.of(entry(10L, 1L, 1, "main"), entry(11L, 99L, 1, "sideboard")),
				List.of(commander), legalitiesFor(1), 1L);

		assertThat(this.deckValidationService.evaluate(DECK_ID).getIssues()).isEmpty();
	}

	// ==================== BATCH EVALUATION ====================

	@Test
	@DisplayName("Should return an empty map for null or empty batch input")
	void shouldReturnEmptyMapForEmptyBatch() {
		assertThat(this.deckValidationService.evaluateAll(null)).isEmpty();
		assertThat(this.deckValidationService.evaluateAll(List.of())).isEmpty();
		verify(this.formatRepository, never()).findAllById(any());
	}

	@Test
	@DisplayName("Should evaluate a page of decks with batched reads")
	void shouldEvaluateBatchWithBatchedReads() {
		final DeckEntity second = new DeckEntity();
		second.setId(2L);
		second.setFormatId(FORMAT_ID);
		second.setStatus(DeckStatus.PENDING_REVIEW.getValue());
		final CardEntity bolt = card(1L, "Lightning Bolt", "Instant");
		final CardEntity counterspell = card(2L, "Counterspell", "Instant");
		final CardInDeckEntity overLimit = entry(10L, 1L, 5, "main");
		final CardInDeckEntity legal = CardInDeckEntity.builder().id(11L).deckId(2L).cardId(2L).quantity(1)
				.section("main").build();

		when(this.formatRepository.findAllById(java.util.Set.of(FORMAT_ID)))
			.thenReturn(List.of(baseFormat()));
		when(this.cardInDeckRepository.findByDeckIdIn(List.of(1L, 2L)))
			.thenReturn(List.of(overLimit, legal));
		when(this.cardRepository.findAllById(any())).thenReturn(List.of(bolt, counterspell));
		when(this.cardLegalityRepository.findByFormatIdAndCardIdIn(eq(FORMAT_ID), any()))
			.thenReturn(List.of(legality(1L, FORMAT_ID, "legal"), legality(2L, FORMAT_ID, "legal")));

		final var results = this.deckValidationService.evaluateAll(List.of(this.deck, second));

		assertThat(results).containsOnlyKeys(1L, 2L);
		assertThat(results.get(1L).getErrors()).extracting(DeckIssue::getCode)
			.containsExactly(DeckIssueCode.MAX_COPIES_EXCEEDED);
		assertThat(results.get(2L).getIssues()).isEmpty();
		verify(this.formatRepository).findAllById(java.util.Set.of(FORMAT_ID));
		verify(this.formatRepository, never()).findById(any());
		verify(this.cardInDeckRepository).findByDeckIdIn(List.of(1L, 2L));
		verify(this.cardRepository).findAllById(any());
		verify(this.cardLegalityRepository).findByFormatIdAndCardIdIn(eq(FORMAT_ID), any());
		verify(this.deckCommanderRepository, never()).findByDeckIdIn(any());
		verify(this.deckRepository, never()).findById(any());
	}

	@Test
	@DisplayName("Should skip legality and commander queries when no deck needs them")
	void shouldSkipOptionalBatchQueries() {
		final CardEntity card = card(1L, "Anything", "Instant");
		when(this.formatRepository.findAllById(java.util.Set.of(FORMAT_ID)))
			.thenReturn(List.of(format(FORMAT_ID, 0, null, 15, 4, false, false)));
		when(this.cardInDeckRepository.findByDeckIdIn(List.of(1L))).thenReturn(List.of(entry(10L, 1L, 1, "main")));
		when(this.cardRepository.findAllById(any())).thenReturn(List.of(card));

		final var results = this.deckValidationService.evaluateAll(List.of(this.deck));

		assertThat(results.get(1L).getIssues()).isEmpty();
		verify(this.deckCommanderRepository, never()).findByDeckIdIn(any());
		verify(this.deckCommanderRepository, never()).findByDeckId(any());
		verify(this.cardLegalityRepository, never()).findByFormatIdAndCardIdIn(any(), any());
		verify(this.cardRepository, never()).findById(any());
	}

	@Test
	@DisplayName("Should batch commander and companion reads for a page")
	void shouldBatchCommanderAndCompanionReads() {
		final DeckEntity second = new DeckEntity();
		second.setId(2L);
		second.setFormatId(FORMAT_ID);
		second.setCompanionCardId(98L);
		second.setStatus(DeckStatus.PENDING_REVIEW.getValue());
		this.deck.setCompanionCardId(99L);
		final CardEntity legend = commanderCard(1L, "Legend", "Legendary Creature — Human", null, "W");
		final CardEntity lurrus = card(99L, "Lurrus of the Dream-Den", "Creature");
		final CardEntity obosh = card(98L, "Obosh, the Preypiercer", "Creature");
		final CardInDeckEntity firstEntry = entry(10L, 1L, 1, "main");
		final CardInDeckEntity secondEntry = CardInDeckEntity.builder().id(11L).deckId(2L).cardId(1L).quantity(1)
				.section("main").build();

		when(this.formatRepository.findAllById(java.util.Set.of(FORMAT_ID)))
			.thenReturn(List.of(commanderFormat()));
		when(this.cardInDeckRepository.findByDeckIdIn(List.of(1L, 2L)))
			.thenReturn(List.of(firstEntry, secondEntry));
		when(this.cardRepository.findAllById(any()))
			.thenReturn(List.of(legend))
			.thenReturn(List.of(lurrus, obosh));
		when(this.cardLegalityRepository.findByFormatIdAndCardIdIn(eq(FORMAT_ID), any()))
			.thenReturn(List.of(legality(1L, FORMAT_ID, "legal"), legality(98L, FORMAT_ID, "legal"),
					legality(99L, FORMAT_ID, "legal")));
		when(this.deckCommanderRepository.findByDeckIdIn(List.of(1L, 2L)))
			.thenReturn(List.of(new DeckCommanderEntity(2L, 1L), new DeckCommanderEntity(1L, 1L)));

		final var results = this.deckValidationService.evaluateAll(List.of(this.deck, second));

		assertThat(results).containsOnlyKeys(1L, 2L);
		assertThat(results.get(1L).getIssues()).isEmpty();
		assertThat(results.get(2L).getIssues()).isEmpty();
		verify(this.deckCommanderRepository).findByDeckIdIn(List.of(1L, 2L));
		verify(this.cardRepository, times(2)).findAllById(any());
		verify(this.cardRepository, never()).findById(any());
	}

	@Test
	@DisplayName("Should reject a batch deck without a format")
	void shouldRejectBatchDeckWithoutFormat() {
		this.deck.setFormatId(null);

		assertThatThrownBy(() -> this.deckValidationService.evaluateAll(List.of(this.deck)))
			.isInstanceOf(InvalidDeckCompositionException.class)
			.hasMessageContaining("Deck format is not specified");
	}

	@Test
	@DisplayName("Should reject a batch deck whose format does not exist")
	void shouldRejectBatchDeckWithMissingFormat() {
		when(this.formatRepository.findAllById(java.util.Set.of(FORMAT_ID))).thenReturn(List.of());

		assertThatThrownBy(() -> this.deckValidationService.evaluateAll(List.of(this.deck)))
			.isInstanceOf(FormatNotFoundException.class);
	}

	// ==================== SINGLE-CARD COPY LIMIT FOR EDITOR OPS ====================

	@Test
	@DisplayName("Should check one card's copy limit across finishes, sections and oracle printings")
	void shouldCheckSingleCardCopyLimit() {
		final UUID oracleId = UUID.randomUUID();
		final CardEntity bolt = card(1L, "Lightning Bolt", "Instant");
		bolt.setOracleId(oracleId);
		final CardEntity boltAlt = card(2L, "Lightning Bolt Alt", "Instant");
		boltAlt.setOracleId(oracleId);
		when(this.formatRepository.findById(FORMAT_ID)).thenReturn(Optional.of(
				format(FORMAT_ID, 0, null, 15, 4, false, false)));
		when(this.cardRepository.findAllById(any())).thenReturn(List.of(bolt, boltAlt));

		final List<CardInDeckEntity> legalRows = List.of(entry(10L, 1L, 2, "main"),
				entry(11L, 1L, 1, "sideboard"), entry(12L, 2L, 1, "main"),
				entry(13L, 1L, 100, "maybeboard"), entry(14L, 77L, 1, "main"));
		assertThat(this.deckValidationService.checkCopyLimit(this.deck, legalRows, 1L, "main")).isEmpty();

		final List<CardInDeckEntity> illegalRows = List.of(entry(10L, 1L, 3, "main"),
				entry(11L, 1L, 2, "sideboard"));
		final DeckValidationService.CopyLimitViolation violation = this.deckValidationService
			.checkCopyLimit(this.deck, illegalRows, 1L, "main").orElseThrow();
		assertThat(violation.cardName()).isEqualTo("Lightning Bolt");
		assertThat(violation.currentQuantity()).isEqualTo(5);
		assertThat(violation.maxAllowed()).isEqualTo(4);
		assertThat(violation.cardId()).isEqualTo(1L);

		bolt.setName(null);
		final DeckValidationService.CopyLimitViolation unnamed = this.deckValidationService
			.checkCopyLimit(this.deck, illegalRows, 1L, "main").orElseThrow();
		assertThat(unnamed.cardName()).isEqualTo("card 1");

		bolt.setCopiesLimit(0);
		assertThat(this.deckValidationService.checkCopyLimit(this.deck, illegalRows, 1L, "main")).isEmpty();
	}

	@Test
	@DisplayName("Should use format legality when checking the copy limit of a tracked format")
	void shouldCheckCopyLimitWithRestrictedLegality() {
		final CardEntity recall = card(1L, "Ancestral Recall", "Instant");
		when(this.formatRepository.findById(FORMAT_ID)).thenReturn(Optional.of(
				format(FORMAT_ID, 0, null, 15, 4, false, true)));
		when(this.cardRepository.findAllById(any())).thenReturn(List.of(recall));
		when(this.cardLegalityRepository.findByFormatIdAndCardIdIn(eq(FORMAT_ID), any()))
			.thenReturn(List.of(legality(1L, FORMAT_ID, "restricted")));

		final DeckValidationService.CopyLimitViolation violation = this.deckValidationService
			.checkCopyLimit(this.deck, List.of(entry(10L, 1L, 2, "main")), 1L, "main").orElseThrow();

		assertThat(violation.currentQuantity()).isEqualTo(2);
		assertThat(violation.maxAllowed()).isEqualTo(1);
	}

	@Test
	@DisplayName("Should return empty when the affected card is missing or only on the maybeboard")
	void shouldSkipMissingOrIgnoredCopyLimitGroups() {
		final CardEntity bolt = card(1L, "Lightning Bolt", "Instant");
		when(this.formatRepository.findById(FORMAT_ID)).thenReturn(Optional.of(
				format(FORMAT_ID, 0, null, 15, 4, false, false)));
		when(this.cardRepository.findAllById(any())).thenReturn(List.of(bolt));

		assertThat(this.deckValidationService.checkCopyLimit(this.deck, List.of(entry(10L, 1L, 1, "main")), null,
				"main"))
			.isEmpty();
		assertThat(this.deckValidationService.checkCopyLimit(this.deck, List.of(entry(10L, 1L, 1, "main")), 999L,
				"main"))
			.isEmpty();
		assertThat(this.deckValidationService.checkCopyLimit(this.deck,
				List.of(entry(10L, 1L, 100, "maybeboard")), 1L, "maybeboard")).isEmpty();
	}

	@Test
	@DisplayName("Should keep copy-limit edits permissive without a format")
	void shouldAllowCopyLimitChecksWithoutFormat() {
		final DeckEntity noFormat = new DeckEntity();
		noFormat.setId(DECK_ID);
		assertThat(this.deckValidationService.checkCopyLimit(noFormat, List.of(entry(10L, 1L, 1, "main")), 1L,
				"main")).isEmpty();

		when(this.formatRepository.findById(FORMAT_ID)).thenReturn(Optional.empty());
		assertThatThrownBy(() -> this.deckValidationService.checkCopyLimit(this.deck,
				List.of(entry(10L, 1L, 1, "main")), 1L, "main"))
			.isInstanceOf(FormatNotFoundException.class);
	}

	@Test
	@DisplayName("Should reject a missing format even when there are no copy-limit rows to check")
	void shouldRejectMissingFormatForEmptyCopyLimitCheck() {
		when(this.formatRepository.findById(FORMAT_ID)).thenReturn(Optional.empty());
		assertThatThrownBy(() -> this.deckValidationService.checkCopyLimits(this.deck, List.of(), Set.of(1L)))
			.isInstanceOf(FormatNotFoundException.class);

		when(this.formatRepository.findById(FORMAT_ID)).thenReturn(Optional.of(
				format(FORMAT_ID, 0, null, 15, 4, false, false)));
		assertThat(this.deckValidationService.checkCopyLimits(this.deck, List.of(), Set.of(1L))).isEmpty();
		assertThat(this.deckValidationService.checkCopyLimits(this.deck, List.of(entry(10L, 1L, 1, "main")),
				Set.of())).isEmpty();
	}

	// ==================== FIXTURES ====================

	private void given(FormatEntity format, List<CardInDeckEntity> entries, List<CardEntity> cards,
			List<CardLegalityEntity> legalities) {
		when(this.deckRepository.findById(DECK_ID)).thenReturn(Optional.of(this.deck));
		when(this.formatRepository.findById(format.getId())).thenReturn(Optional.of(format));
		when(this.cardInDeckRepository.findByDeckId(DECK_ID)).thenReturn(entries);
		if (!entries.isEmpty()) {
			when(this.cardRepository.findAllById(any())).thenReturn(cards);
		}
		final List<CardLegalityEntity> effectiveLegalities = new ArrayList<>(legalities);
		if (this.deck.getCompanionCardId() != null) {
			final CardEntity companion = cards.stream()
					.filter(card -> card.getId().equals(this.deck.getCompanionCardId()))
					.findFirst()
					.orElseThrow(() -> new IllegalArgumentException("Companion card missing from fixture"));
			when(this.cardRepository.findById(this.deck.getCompanionCardId())).thenReturn(Optional.of(companion));
			if (format.isTracksLegality() && effectiveLegalities.stream()
					.noneMatch(legality -> legality.getCardId().equals(this.deck.getCompanionCardId()))) {
				effectiveLegalities.add(legality(this.deck.getCompanionCardId(), format.getId(), "legal"));
			}
		}
		if (format.isTracksLegality() && !cards.isEmpty()) {
			when(this.cardLegalityRepository.findByFormatIdAndCardIdIn(eq(format.getId()), any()))
					.thenReturn(effectiveLegalities);
		}
	}

	private void givenCommanders(FormatEntity format, List<CardInDeckEntity> entries, List<CardEntity> cards,
			List<CardLegalityEntity> legalities, Long... commanderIds) {
		this.given(format, entries, cards, legalities);
		final List<DeckCommanderEntity> commanders = new ArrayList<>();
		for (final Long commanderId : commanderIds) {
			commanders.add(new DeckCommanderEntity(DECK_ID, commanderId));
		}
		when(this.deckCommanderRepository.findByDeckId(DECK_ID)).thenReturn(commanders);
	}

	private static DeckIssue singleIssue(DeckValidationResult result) {
		assertThat(result.getIssues()).hasSize(1);
		return result.getIssues().get(0);
	}

	private static FormatEntity baseFormat() {
		return format(FORMAT_ID, 0, null, 15, 4, false, true);
	}

	private static FormatEntity commanderFormat() {
		return FormatEntity.builder()
				.id(FORMAT_ID)
				.name("Commander")
				.minDeckSize(0)
				.maxDeckSize(null)
				.maxSideboardSize(null)
				.maxCopies(1)
				.singleton(true)
				.requiresCommander(true)
				.tracksLegality(true)
				.build();
	}

	private static CardEntity commanderCard(long id, String name, String typeLine, String text, String colorIdentity,
			String... subtypes) {
		final CardEntity card = card(id, name, typeLine.contains("Creature") ? "Creature" : "Enchantment");
		card.setTypeLine(typeLine);
		card.setCardText(text);
		card.setSubtypes(List.of(subtypes));
		card.setKeywords(List.of());
		card.setColorIdentity(colorIdentity);
		return card;
	}

	private static FormatEntity format(long id, int minDeckSize, Integer maxDeckSize, Integer maxSideboardSize,
			int maxCopies, boolean singleton, boolean tracksLegality) {
		return FormatEntity.builder()
				.id(id)
				.name("Test Format")
				.minDeckSize(minDeckSize)
				.maxDeckSize(maxDeckSize)
				.maxSideboardSize(maxSideboardSize)
				.maxCopies(maxCopies)
				.singleton(singleton)
				.requiresCommander(false)
				.tracksLegality(tracksLegality)
				.build();
	}

	private static CardEntity card(long id, String name, String type) {
		final CardEntity card = new CardEntity();
		card.setId(id);
		card.setName(name);
		card.setCardType(type);
		card.setCmc(1);
		card.setIsBasicLand(false);
		return card;
	}

	private static CardInDeckEntity entry(long id, long cardId, int quantity, String section) {
		return CardInDeckEntity.builder()
				.id(id)
				.deckId(DECK_ID)
				.cardId(cardId)
				.quantity(quantity)
				.section(section)
				.build();
	}

	private static CardLegalityEntity legality(long cardId, long formatId, String status) {
		final CardLegalityEntity entity = new CardLegalityEntity();
		entity.setCardId(cardId);
		entity.setFormatId(formatId);
		entity.setLegalityStatus(status);
		return entity;
	}

	private static List<CardLegalityEntity> legalitiesFor(int cardCount) {
		final List<CardLegalityEntity> legalities = new ArrayList<>();
		for (long cardId = 1; cardId <= cardCount; cardId++) {
			legalities.add(legality(cardId, FORMAT_ID, "legal"));
		}
		return legalities;
	}
}
