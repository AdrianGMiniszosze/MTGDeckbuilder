package com.deckbuilder.mtgdeckbuilder.contract;

import com.deckbuilder.apigenerator.openapi.api.model.CardDeckDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CompleteDeckDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckIssueDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckSummaryDTO;
import com.deckbuilder.mtgdeckbuilder.contract.mapper.DeckMapper;
import com.deckbuilder.mtgdeckbuilder.contract.mapper.DeckValidationMapper;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidDeckCompositionException;
import com.deckbuilder.mtgdeckbuilder.model.Deck;
import com.deckbuilder.mtgdeckbuilder.model.Deck.CardInDeck;
import com.deckbuilder.mtgdeckbuilder.model.DeckIssue;
import com.deckbuilder.mtgdeckbuilder.model.DeckIssueCode;
import com.deckbuilder.mtgdeckbuilder.model.DeckStatus;
import com.deckbuilder.mtgdeckbuilder.model.DeckSummary;
import com.deckbuilder.mtgdeckbuilder.model.DeckValidationResult;
import com.deckbuilder.mtgdeckbuilder.model.IssueSeverity;
import com.deckbuilder.mtgdeckbuilder.model.ValidationStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Deck Mapper Tests")
class DeckMapperTest {

	private final DeckMapper mapper = Mappers.getMapper(DeckMapper.class);

	@BeforeEach
	void wireValidationMapper() {
		ReflectionTestUtils.setField(this.mapper, "deckValidationMapper",
				Mappers.getMapper(DeckValidationMapper.class));
	}

	@Test
	@DisplayName("Should map commander ids in both directions")
	void mapsCommanderIds() {
		final Deck deck = Deck.builder().id(1L).name("Commander Deck").userId(2L).formatId(3L)
			.commanderCardIds(List.of(10L, 20L)).build();

		final DeckDTO dto = this.mapper.toDeckDTO(deck, null);

		assertThat(dto.getCommander_card_ids()).containsExactly(10, 20);
		assertThat(this.mapper.toDeck(dto).getCommanderCardIds()).containsExactly(10L, 20L);
	}

	@Test
	@DisplayName("Should expose the read-only deck version on deck payloads")
	void mapsDeckVersion() {
		final Deck deck = Deck.builder().id(1L).version(7L).name("Versioned").userId(2L).formatId(3L).build();

		assertThat(this.mapper.toDeckDTO(deck, null).getVersion()).isEqualTo(7);
		assertThat(this.mapper.toCompleteDeckDTO(deck, null, true).getVersion()).isEqualTo(7);
		final DeckDTO input = DeckDTO.builder().deck_name("Input").format(3).version(99).build();
		assertThat(this.mapper.toDeck(input).getVersion()).isNull();
	}

	@Test
	void ignoresServerManagedValuesOnDeckInput() {
		final LocalDateTime timestamp = LocalDateTime.of(2026, 12, 25, 12, 0);
		final DeckDTO input = DeckDTO.builder()
				.id(91)
				.deck_name("Renamed")
				.description("Editable description")
				.tournament("Editable tournament")
				.format(3)
				.parent_deck_id(92)
				.share_url("https://example.test/forged")
				.user_id(93)
				.creation_date(timestamp)
				.last_modification(timestamp)
				.version(94)
				.status(DeckDTO.Status.PUBLISHED)
				.submitted_at(timestamp)
				.reviewed_at(timestamp)
				.review_note("forged review")
				.build();

		final Deck deck = this.mapper.toDeck(input);

		assertThat(deck.getName()).isEqualTo("Renamed");
		assertThat(deck.getDescription()).isEqualTo("Editable description");
		assertThat(deck.getTournament()).isEqualTo("Editable tournament");
		assertThat(deck.getFormatId()).isEqualTo(3L);
		assertThat(deck.getId()).isNull();
		assertThat(deck.getParentDeckId()).isNull();
		assertThat(deck.getShareUrl()).isNull();
		assertThat(deck.getUserId()).isNull();
		assertThat(deck.getCreated()).isNull();
		assertThat(deck.getModified()).isNull();
		assertThat(deck.getVersion()).isNull();
		assertThat(deck.getStatus()).isNull();
		assertThat(deck.getSubmittedAt()).isNull();
		assertThat(deck.getReviewedAt()).isNull();
		assertThat(deck.getReviewNote()).isNull();
	}

	@Test
	@DisplayName("Should map the etched finish")
	void mapsEtchedFinish() {
		final Deck.CardInDeck card = new Deck.CardInDeck(1L, 2L, 3L, 1, "main", "etched");

		assertThat(this.mapper.toCardDeckDTO(card).getFinish()).isEqualTo(CardDeckDTO.Finish.ETCHED);
	}

	@Test
	@DisplayName("Should hide the review note from lists and anonymous detail")
	void hidesReviewNoteFromPublicPayloads() {
		final Deck deck = Deck.builder().id(1L).name("Published").userId(2L).formatId(3L)
			.status(DeckStatus.PUBLISHED).reviewNote("Owner only").build();

		assertThat(this.mapper.toCompleteDeckDTO(deck, null, true).getReview_note())
			.isEqualTo("Owner only");
		assertThat(this.mapper.toCompleteDeckDTO(deck, null, false).getReview_note()).isNull();
		assertThat(this.mapper.toCompleteDecksDTO(List.of(deck)).getFirst().getReview_note()).isNull();
	}

	@Test
	@DisplayName("Should map commander ids into every deck response")
	void mapsCommanderIdsIntoCompleteDeckAndList() {
		final Deck deck = Deck.builder().id(1L).name("Commander Deck").userId(2L).formatId(3L)
			.commanderCardIds(List.of(7L)).build();

		assertThat(this.mapper.toDeckDTO(deck).getCommander_card_ids()).containsExactly(7);
		assertThat(this.mapper.toCompleteDeckDTO(deck).getCommander_card_ids()).containsExactly(7);
		assertThat(this.mapper.toCompleteDeckDTO(deck, null, true).getCommander_card_ids()).containsExactly(7);
	}

	@Test
	void mapsSectionEnumToDatabaseValue() {
		final CardDeckDTO dto = CardDeckDTO.builder()
			.card_id(1)
			.deck_id(2)
			.quantity(3)
			.section(CardDeckDTO.Section.SIDEBOARD)
			.build();

		final CardInDeck card = this.mapper.toCardInDeck(dto);

		assertThat(card.getSection()).isEqualTo("sideboard");
	}

	@Test
	void mapsSectionDatabaseValueToEnum() {
		final CardInDeck card = new CardInDeck(1L, 10L, 2L, 3, "maybeboard");

		final CardDeckDTO dto = this.mapper.toCardDeckDTO(card);

		assertThat(dto.getSection()).isEqualTo(CardDeckDTO.Section.MAYBEBOARD);
	}

	@Test
	void rejectsUnknownSection() {
		final CardInDeck card = new CardInDeck(1L, 10L, 2L, 3, "graveyard");

		assertThatThrownBy(() -> this.mapper.toCardDeckDTO(card))
			.isInstanceOf(InvalidDeckCompositionException.class)
			.hasMessageContaining("Invalid section");
	}

	@Test
	void keepsNullSectionForDefaulting() {
		final CardDeckDTO dto = CardDeckDTO.builder().card_id(1).deck_id(2).quantity(3).build();

		assertThat(this.mapper.toCardInDeck(dto).getSection()).isNull();
	}

	@Test
	@DisplayName("Should attach the diagnosis to a deck response")
	void mapsDiagnosisIntoDeckDTO() {
		final Deck deck = Deck.builder().id(1L).name("Test Deck").userId(2L).formatId(3L)
			.status(DeckStatus.PUBLISHED).build();

		final DeckDTO dto = this.mapper.toDeckDTO(deck, illegalResult());

		assertThat(dto.getStatus()).isEqualTo(DeckDTO.Status.PUBLISHED);
		assertThat(dto.getValidation_status()).isEqualTo(DeckDTO.Validation_status.ILLEGAL);
		assertThat(dto.getIssue_count().getErrors()).isEqualTo(1);
		assertThat(dto.getIssue_count().getWarnings()).isEqualTo(1);
		assertThat(dto.getIssues()).hasSize(2);
		assertThat(dto.getIssues().getFirst().getSection()).isEqualTo(DeckIssueDTO.Section.SIDEBOARD);
	}

	@Test
	@DisplayName("Should attach the diagnosis to a complete deck response")
	void mapsDiagnosisIntoCompleteDeckDTO() {
		final Deck deck = Deck.builder().id(1L).name("Test Deck").userId(2L).formatId(3L)
			.status(DeckStatus.DRAFT)
			.cards(List.of(new CardInDeck(10L, 100L, 1L, 4, "main"),
				new CardInDeck(11L, 101L, 1L, 2, "sideboard")))
			.build();

		final CompleteDeckDTO dto = this.mapper.toCompleteDeckDTO(deck, illegalResult(), true);

		assertThat(dto.getStatus()).isEqualTo(CompleteDeckDTO.Status.DRAFT);
		assertThat(dto.getValidation_status()).isEqualTo(CompleteDeckDTO.Validation_status.ILLEGAL);
		assertThat(dto.getIssue_count().getErrors()).isEqualTo(1);
		assertThat(dto.getMain_board()).hasSize(1);
		assertThat(dto.getSide_board()).hasSize(1);
		assertThat(dto.getIssues()).hasSize(2);
	}

	@Test
	@DisplayName("Should return no issue counts without a diagnosis")
	void returnsNullIssueCountWithoutDiagnosis() {
		assertThat(this.mapper.issueCount(null)).isNull();
	}

	@Test
	@DisplayName("Should keep a null section when mapping to the API")
	void keepsNullSectionWhenMappingToApi() {
		final CardDeckDTO dto = this.mapper.toCardDeckDTO(new CardInDeck(1L, 10L, 2L, 3, null));

		assertThat(dto.getSection()).isNull();
	}

	@Test
	@DisplayName("Should map card rarity, unknown rarities and nulls")
	void mapsCardRarity() {
		final CardInDeck mythic = CardInDeck.builder().id(1L).cardId(10L).deckId(2L).quantity(1)
			.section("main").rarity("MYTHIC").layout("split").build();
		final CardInDeck unknown = CardInDeck.builder().id(2L).cardId(11L).deckId(2L).quantity(1)
			.section("main").rarity("foil-only").build();
		final CardInDeck noRarity = CardInDeck.builder().id(3L).cardId(12L).deckId(2L).quantity(1)
			.section("main").build();

		assertThat(this.mapper.toCardDeckDTO(mythic).getRarity()).isEqualTo(CardDeckDTO.Rarity.MYTHIC);
		assertThat(this.mapper.toCardDeckDTO(mythic).getLayout()).isEqualTo("split");
		assertThat(this.mapper.toCardDeckDTO(unknown).getRarity()).isEqualTo(CardDeckDTO.Rarity.SPECIAL);
		assertThat(this.mapper.toCardDeckDTO(noRarity).getRarity()).isNull();
	}

	@Test
	@DisplayName("Should leave the diagnosis empty when listing decks")
	void leavesDiagnosisEmptyOnListMapping() {
		final Deck deck = Deck.builder().id(1L).name("Test Deck").userId(2L).formatId(3L)
			.status(DeckStatus.DRAFT).build();

		final CompleteDeckDTO dto = this.mapper.toCompleteDeckDTO(deck);

		assertThat(dto.getStatus()).isEqualTo(CompleteDeckDTO.Status.DRAFT);
		assertThat(dto.getValidation_status()).isNull();
		assertThat(dto.getIssue_count()).isNull();
		assertThat(dto.getIssues()).isNull();
	}

	@Test
	@DisplayName("Should map a deck summary")
	void mapsDeckSummary() {
		final LocalDateTime created = LocalDateTime.of(2026, 11, 2, 18, 21, 4);
		final LocalDateTime modified = LocalDateTime.of(2026, 12, 7, 10, 2, 44);
		final DeckSummary summary = DeckSummary.builder()
			.id(12L).userId(3L).deckName("Dragones de demo").formatId(1L)
			.status(DeckStatus.DRAFT).isPrivate(true).created(created).modified(modified)
			.mainCount(60).sideboardCount(15).maybeboardCount(0).build();

		final DeckSummaryDTO dto = this.mapper.toDeckSummaryDTO(summary);

		assertThat(dto.getId()).isEqualTo(12);
		assertThat(dto.getUser_id()).isEqualTo(3);
		assertThat(dto.getDeck_name()).isEqualTo("Dragones de demo");
		assertThat(dto.getFormat()).isEqualTo(1);
		assertThat(dto.getStatus()).isEqualTo(DeckSummaryDTO.Status.DRAFT);
		assertThat(dto.getCreation_date()).isEqualTo(created);
		assertThat(dto.getLast_modification()).isEqualTo(modified);
		assertThat(dto.getMain_count()).isEqualTo(60);
		assertThat(dto.getSideboard_count()).isEqualTo(15);
		assertThat(dto.getMaybeboard_count()).isZero();
	}

	private static DeckValidationResult illegalResult() {
		return DeckValidationResult.builder()
			.deckId(1L)
			.status(DeckStatus.DRAFT)
			.validationStatus(ValidationStatus.ILLEGAL)
			.issues(List.of(
				DeckIssue.builder().severity(IssueSeverity.ERROR).code(DeckIssueCode.CARD_BANNED)
					.message("Black Lotus is banned").cardId(10L).deckContentId(20L).section("sideboard")
					.build(),
				DeckIssue.builder().severity(IssueSeverity.WARNING).code(DeckIssueCode.LEGALITY_UNKNOWN)
					.message("Unknown legality").cardId(11L).build()))
			.build();
	}
}
