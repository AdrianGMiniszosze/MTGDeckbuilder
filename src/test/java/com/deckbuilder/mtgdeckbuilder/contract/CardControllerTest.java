package com.deckbuilder.mtgdeckbuilder.contract;

import com.deckbuilder.apigenerator.openapi.api.model.CardDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CardLegalityDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CardPrintingDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CardPrintingsResponseDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CardRulingDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CardSearchResponseDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CardTagDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CardTagRequestDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CardTagUpdateDTO;
import com.deckbuilder.mtgdeckbuilder.application.CardService;
import com.deckbuilder.mtgdeckbuilder.application.CardTagService;
import com.deckbuilder.mtgdeckbuilder.application.CanonicalCardTagService;
import com.deckbuilder.mtgdeckbuilder.contract.mapper.CardMapper;
import com.deckbuilder.mtgdeckbuilder.contract.mapper.CardTagMapper;
import com.deckbuilder.mtgdeckbuilder.contract.mapper.CanonicalCardTagMapper;
import com.deckbuilder.mtgdeckbuilder.infrastructure.config.PaginationConfig;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.CardNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.CardTagNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidQueryParameterException;
import com.deckbuilder.mtgdeckbuilder.model.Card;
import com.deckbuilder.mtgdeckbuilder.model.CardLegality;
import com.deckbuilder.mtgdeckbuilder.model.CardPrinting;
import com.deckbuilder.mtgdeckbuilder.model.CardPrintingsResult;
import com.deckbuilder.mtgdeckbuilder.model.CardRuling;
import com.deckbuilder.mtgdeckbuilder.model.CardSearchCriteria;
import com.deckbuilder.mtgdeckbuilder.model.CardSearchResult;
import com.deckbuilder.mtgdeckbuilder.model.CardTag;
import com.deckbuilder.mtgdeckbuilder.model.ColorMatchMode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Card Controller Tests")
class CardControllerTest {

	@Mock
	private CardService cardService;

	@Mock
	private CardTagService cardTagService;

	@Mock
	private CanonicalCardTagService canonicalCardTagService;

	@Mock
	private CardMapper cardMapper;

	@Mock
	private CardTagMapper cardTagMapper;

	@Mock
	private CanonicalCardTagMapper canonicalCardTagMapper;

	@Spy
	private PaginationConfig paginationConfig = new PaginationConfig();

	@InjectMocks
	private CardController cardController;

	private Card testCard;
	private CardDTO testCardDTO;

	// Additional test data for search endpoint tests
	private Card testCard2;
	private CardDTO testCardDTO2;

	@BeforeEach
	void setUp() {
		this.testCard = Card.builder().id(1L).name("Lightning Bolt").manaCost("{R}").typeLine("Instant")
				.cardText("Lightning Bolt deals 3 damage to any target.").rarity("Common").build();

		this.testCardDTO = CardDTO.builder().id(1).card_name("Lightning Bolt").mana_cost("{R}").cmc(1)
				.color_identity("R").type_line("Instant").card_type("Instant").rarity(CardDTO.Rarity.COMMON)
				.card_text("Lightning Bolt deals 3 damage to any target.").image_url("https://example.com/card.jpg")
				.language("en").loyalty("3").build();

		// Additional test data for search endpoint tests
		this.testCard2 = Card.builder()
			.id(2L)
			.name("Lightning Strike")
			.manaCost("{1}{R}")
			.cmc(2)
			.cardType("Instant")
			.rarity("common")
			.cardText("Lightning Strike deals 3 damage to any target.")
			.colorIdentity("R")
			.build();

		this.testCardDTO2 = CardDTO.builder()
			.id(2)
			.card_name("Lightning Strike")
			.mana_cost("{1}{R}")
			.cmc(2)
			.card_type("Instant")
			.rarity(CardDTO.Rarity.COMMON)
			.card_text("Lightning Strike deals 3 damage to any target.")
			.color_identity("R")
			.image_url("https://example.com/lightning_strike.jpg")
			.language("en")
			.type_line("Instant")
			.build();
	}

	@Test
	@DisplayName("Should list all cards")
	void shouldListAllCards() {
		// Given
		final Card card2 = Card.builder().id(2L).name("Counterspell").build();
		final CardDTO cardDTO2 = CardDTO.builder().id(2).card_name("Counterspell").mana_cost("{U}{U}").cmc(2)
				.color_identity("U").type_line("Instant").card_type("Instant").rarity(CardDTO.Rarity.UNCOMMON)
				.card_text("Counter target spell.").image_url("https://example.com/counterspell.jpg").language("en")
				.build();

		when(this.cardService.getAllCardsPage(10, 0, false))
				.thenReturn(CardSearchResult.of(Arrays.asList(this.testCard, card2), 2));
		when(this.cardMapper.toDto(this.testCard)).thenReturn(this.testCardDTO);
		when(this.cardMapper.toDto(card2)).thenReturn(cardDTO2);

		// When
		final ResponseEntity<CardSearchResponseDTO> response = this.cardController.listCards(10, 0, null);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody().getCards()).hasSize(2);
		assertThat(response.getBody().getCards().get(0).getCard_name()).isEqualTo("Lightning Bolt");
		assertThat(response.getBody().getCards().get(1).getCard_name()).isEqualTo("Counterspell");
		assertThat(response.getBody().getTotal_count()).isEqualTo(2);
		verify(this.cardService, times(1)).getAllCardsPage(10, 0, false);
		verify(this.cardMapper, times(2)).toDto(any(Card.class));
	}

	@Test
	@DisplayName("Should list cards with default pagination")
	void shouldListCardsWithDefaultPagination() {
		// Given
		when(this.cardService.getAllCardsPage(20, 0, false))
				.thenReturn(CardSearchResult.of(List.of(this.testCard), 1));
		when(this.cardMapper.toDto(this.testCard)).thenReturn(this.testCardDTO);

		// When
		final ResponseEntity<CardSearchResponseDTO> response = this.cardController.listCards(null, null, null);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody().getCards()).hasSize(1);
		verify(this.cardService, times(1)).getAllCardsPage(20, 0, false);
	}

	@Test
	@DisplayName("Should include obsolete cards when requested")
	void shouldListCardsIncludingObsolete() {
		// Given
		when(this.cardService.getAllCardsPage(10, 0, true))
				.thenReturn(CardSearchResult.of(List.of(this.testCard), 1));
		when(this.cardMapper.toDto(this.testCard)).thenReturn(this.testCardDTO);

		// When
		final ResponseEntity<CardSearchResponseDTO> response = this.cardController.listCards(10, 0, true);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody().getCards()).hasSize(1);
		verify(this.cardService, times(1)).getAllCardsPage(10, 0, true);
	}

	// ========================================
	// Card Variant Tests (Critical Missing)
	// ========================================

	@Test
	@DisplayName("Should include variant metadata in response")
	void shouldIncludeVariantMetadataInResponse() {
		// Given
		final CardDTO variantCardDTO = CardDTO.builder()
			.id(this.testCardDTO.getId())
			.card_name(this.testCardDTO.getCard_name())
			.mana_cost(this.testCardDTO.getMana_cost())
			.cmc(this.testCardDTO.getCmc())
			.color_identity(this.testCardDTO.getColor_identity())
			.type_line(this.testCardDTO.getType_line())
			.card_type(this.testCardDTO.getCard_type())
			.rarity(this.testCardDTO.getRarity())
			.card_text(this.testCardDTO.getCard_text())
			.image_url(this.testCardDTO.getImage_url())
			.language(this.testCardDTO.getLanguage())
			.collector_number("001")
			.foil(true)
			.promo(true)
			.variation(true)
			.build();

		final Card variantCard = this.testCard.toBuilder()
				.collectorNumber("001")
				.foil(true)
				.promo(true)
				.variation(true)
				.build();

		when(this.cardService.getCardById(1L)).thenReturn(Optional.of(variantCard));
		when(this.cardMapper.toDto(variantCard)).thenReturn(variantCardDTO);

		// When
		final ResponseEntity<CardDTO> response = this.cardController.getCardById(1);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody().getCollector_number()).isEqualTo("001");
		assertThat(response.getBody().getFoil()).isTrue();
		assertThat(response.getBody().getPromo()).isTrue();
		assertThat(response.getBody().getVariation()).isTrue();
	}

	// ========================================
	// Search Endpoint Tests
	// ========================================

	@Test
	@DisplayName("Should search cards with basic name filter")
	void shouldSearchCardsWithBasicNameFilter() {
		// Given
		final List<Card> searchResults = Arrays.asList(testCard, testCard2);
		final CardSearchResult result = CardSearchResult.of(searchResults, 2);

		when(cardService.searchCardsWithCriteria(any(CardSearchCriteria.class), eq(20), eq(0)))
			.thenReturn(result);
		when(cardMapper.toDto(testCard)).thenReturn(testCardDTO);
		when(cardMapper.toDto(testCard2)).thenReturn(testCardDTO2);

		// When
		ResponseEntity<CardSearchResponseDTO> response = cardController.searchCards(
			"Lightning", null, null, null, null,
			null, null, null, null,
			null, null, null, null,
			null, null, null, null,
			null, null, null, null,
			null, null
		, null, null);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody()).isNotNull();
		assertThat(response.getBody().getCards()).hasSize(2);
		assertThat(response.getBody().getTotal_count()).isEqualTo(2);
		assertThat(response.getBody().getPage_info().getCurrent_page()).isEqualTo(0);
		assertThat(response.getBody().getPage_info().getPage_size()).isEqualTo(20);

		verify(cardService).searchCardsWithCriteria(any(CardSearchCriteria.class), eq(20), eq(0));
	}

	@Test
	@DisplayName("Should forward the unique flag to the search criteria")
	void shouldForwardUniqueFlag() {
		// Given
		when(cardService.searchCardsWithCriteria(any(CardSearchCriteria.class), eq(20), eq(0)))
			.thenReturn(CardSearchResult.of(List.of(testCard), 1));
		when(cardMapper.toDto(testCard)).thenReturn(testCardDTO);

		// When
		cardController.searchCards(
			null, null, null, null, null,
			null, null, null, null,
			null, null, null, null,
			null, null, null, null,
			null, null, null, null,
			null, null, true, null
		);

		// Then
		final ArgumentCaptor<CardSearchCriteria> criteriaCaptor = ArgumentCaptor.forClass(CardSearchCriteria.class);
		verify(cardService).searchCardsWithCriteria(criteriaCaptor.capture(), eq(20), eq(0));
		assertThat(criteriaCaptor.getValue().getUnique()).isTrue();
	}

	@Test
	@DisplayName("Should forward colors_match to the search criteria")
	void shouldForwardColorsMatch() {
		// Given
		when(cardService.searchCardsWithCriteria(any(CardSearchCriteria.class), eq(20), eq(0)))
			.thenReturn(CardSearchResult.of(List.of(testCard), 1));
		when(cardMapper.toDto(testCard)).thenReturn(testCardDTO);

		// When
		cardController.searchCards(
			null, null, null, "WU", "within",
			null, null, null, null,
			null, null, null, null,
			null, null, null, null,
			null, null, null, null,
			null, null
		, null, null);

		// Then
		final ArgumentCaptor<CardSearchCriteria> criteriaCaptor = ArgumentCaptor.forClass(CardSearchCriteria.class);
		verify(cardService).searchCardsWithCriteria(criteriaCaptor.capture(), eq(20), eq(0));
		assertThat(criteriaCaptor.getValue().getColors()).isEqualTo("WU");
		assertThat(criteriaCaptor.getValue().getColorsMatch()).isEqualTo(ColorMatchMode.WITHIN);
	}

	@Test
	@DisplayName("Should search cards with multiple filters")
	void shouldSearchCardsWithMultipleFilters() {
		// Given
		final List<Card> searchResults = Arrays.asList(testCard);
		final CardSearchResult result = CardSearchResult.of(searchResults, 1);

		when(cardService.searchCardsWithCriteria(any(CardSearchCriteria.class), eq(10), eq(0)))
			.thenReturn(result);
		when(cardMapper.toDto(testCard)).thenReturn(testCardDTO);

		// When
		ResponseEntity<CardSearchResponseDTO> response = cardController.searchCards(
			"Lightning", "Instant", "common", "R", null,
			1, 3, null, null,
			null, null, null, null,
			"damage", null, null, null,
			"en", 10, 0, null, "name", "asc"
		, null, null);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody()).isNotNull();
		assertThat(response.getBody().getCards()).hasSize(1);
		assertThat(response.getBody().getCards().get(0).getCard_name()).isEqualTo("Lightning Bolt");
		assertThat(response.getBody().getTotal_count()).isEqualTo(1);

		verify(cardService).searchCardsWithCriteria(any(CardSearchCriteria.class), eq(10), eq(0));
	}

	@Test
	@DisplayName("Should handle pagination correctly")
	void shouldHandlePaginationCorrectly() {
		// Given
		final List<Card> searchResults = Arrays.asList(testCard2);
		final CardSearchResult result = CardSearchResult.of(searchResults, 25); // Total 25 cards

		when(cardService.searchCardsWithCriteria(any(CardSearchCriteria.class), eq(10), eq(1)))
			.thenReturn(result);
		when(cardMapper.toDto(testCard2)).thenReturn(testCardDTO2);

		// When
		ResponseEntity<CardSearchResponseDTO> response = cardController.searchCards(
			"Lightning", null, null, null, null,
			null, null, null, null,
			null, null, null, null,
			null, null, null, null,
			null, 10, 1, null, null, null
		, null, null);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody()).isNotNull();
		assertThat(response.getBody().getPage_info().getCurrent_page()).isEqualTo(1);
		assertThat(response.getBody().getPage_info().getPage_size()).isEqualTo(10);
		assertThat(response.getBody().getPage_info().getTotal_pages()).isEqualTo(3); // ceil(25/10)
		assertThat(response.getBody().getPage_info().getHas_next_page()).isTrue();
		assertThat(response.getBody().getPage_info().getHas_previous_page()).isTrue();

		verify(cardService).searchCardsWithCriteria(any(CardSearchCriteria.class), eq(10), eq(1));
	}

	@Test
	@DisplayName("Should get random cards with basic parameters")
	void shouldGetRandomCardsWithBasicParameters() {
		// Given
		final List<Card> randomCards = Arrays.asList(testCard, testCard2);
		when(cardService.getRandomCards(2, null, null, null))
			.thenReturn(randomCards);
		when(cardMapper.toDto(testCard)).thenReturn(testCardDTO);
		when(cardMapper.toDto(testCard2)).thenReturn(testCardDTO2);

		// When
		ResponseEntity<List<CardDTO>> response = cardController.getRandomCards(2, null, null, null);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody()).hasSize(2);
		assertThat(response.getBody().get(0).getCard_name()).isEqualTo("Lightning Bolt");
		assertThat(response.getBody().get(1).getCard_name()).isEqualTo("Lightning Strike");

		verify(cardService).getRandomCards(2, null, null, null);
	}

	@Test
	@DisplayName("Should get random cards with filters")
	void shouldGetRandomCardsWithFilters() {
		// Given
		final List<Card> randomCards = Arrays.asList(testCard);
		when(cardService.getRandomCards(1, "Instant", "common", 1L))
			.thenReturn(randomCards);
		when(cardMapper.toDto(testCard)).thenReturn(testCardDTO);

		// When
		ResponseEntity<List<CardDTO>> response = cardController.getRandomCards(1, "Instant", "common", 1);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody()).hasSize(1);
		assertThat(response.getBody().get(0).getCard_name()).isEqualTo("Lightning Bolt");
		assertThat(response.getBody().get(0).getCard_type()).isEqualTo("Instant");

		verify(cardService).getRandomCards(1, "Instant", "common", 1L);
	}

	@Test
	@DisplayName("Should reject a random card count outside 1-50")
	void shouldRejectRandomCountOutsideRange() {
		// When / Then
		assertThatThrownBy(() -> this.cardController.getRandomCards(0, null, null, null))
				.isInstanceOf(InvalidQueryParameterException.class)
				.hasMessageContaining("between 1 and 50");
		assertThatThrownBy(() -> this.cardController.getRandomCards(51, null, null, null))
				.isInstanceOf(InvalidQueryParameterException.class)
				.hasMessageContaining("between 1 and 50");
	}

	@Test
	@DisplayName("Should use default values for null parameters")
	void shouldUseDefaultValuesForNullParameters() {
		// Given
		final List<Card> searchResults = Arrays.asList(testCard);
		final CardSearchResult result = CardSearchResult.of(searchResults, 1);

		when(cardService.searchCardsWithCriteria(any(CardSearchCriteria.class), eq(20), eq(0)))
			.thenReturn(result);
		when(cardMapper.toDto(testCard)).thenReturn(testCardDTO);

		// When
		ResponseEntity<CardSearchResponseDTO> response = cardController.searchCards(
			null, null, null, null, null,
			null, null, null, null,
			null, null, null, null,
			null, null, null, null,
			null, null, null, null, null, null
		, null, null);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody().getPage_info().getCurrent_page()).isEqualTo(0);
		assertThat(response.getBody().getPage_info().getPage_size()).isEqualTo(20);

		final ArgumentCaptor<CardSearchCriteria> criteriaCaptor = ArgumentCaptor.forClass(CardSearchCriteria.class);
		verify(cardService).searchCardsWithCriteria(criteriaCaptor.capture(), eq(20), eq(0));
		assertThat(criteriaCaptor.getValue().getUnique()).isFalse();
		assertThat(criteriaCaptor.getValue().getColorsMatch()).isEqualTo(ColorMatchMode.EXACT);
	}

	@Test
	@DisplayName("Should map set and format filters into the criteria")
	void shouldMapSetAndFormatFilters() {
		// Given
		when(cardService.searchCardsWithCriteria(any(CardSearchCriteria.class), eq(20), eq(0)))
			.thenReturn(CardSearchResult.of(List.of(testCard), 1));
		when(cardMapper.toDto(testCard)).thenReturn(testCardDTO);

		// When
		cardController.searchCards(
			"Lightning", null, null, null, null,
			null, null, null, null,
			null, null, 18, 2,
			null, null, null, null,
			null, null, null, null,
			null, null
		, null, null);

		// Then
		final ArgumentCaptor<CardSearchCriteria> criteriaCaptor = ArgumentCaptor.forClass(CardSearchCriteria.class);
		verify(cardService).searchCardsWithCriteria(criteriaCaptor.capture(), eq(20), eq(0));
		assertThat(criteriaCaptor.getValue().getSetId()).isEqualTo(18L);
		assertThat(criteriaCaptor.getValue().getFormatId()).isEqualTo(2L);
	}

	@Test
	@DisplayName("Should default the random card count to one")
	void shouldDefaultRandomCardCount() {
		// Given
		when(cardService.getRandomCards(1, null, null, null)).thenReturn(List.of(testCard));
		when(cardMapper.toDto(testCard)).thenReturn(testCardDTO);

		// When
		final ResponseEntity<List<CardDTO>> response = cardController.getRandomCards(null, null, null, null);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		verify(cardService).getRandomCards(1, null, null, null);
	}

	@Test
	@DisplayName("Should handle empty search results")
	void shouldHandleEmptySearchResults() {
		// Given
		final CardSearchResult result = CardSearchResult.of(Arrays.asList(), 0);

		when(cardService.searchCardsWithCriteria(any(CardSearchCriteria.class), eq(20), eq(0)))
			.thenReturn(result);

		// When
		ResponseEntity<CardSearchResponseDTO> response = cardController.searchCards(
			"NonexistentCard", null, null, null, null,
			null, null, null, null,
			null, null, null, null,
			null, null, null, null,
			null, null, null, null, null, null
		, null, null);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody().getCards()).isEmpty();
		assertThat(response.getBody().getTotal_count()).isEqualTo(0);
		assertThat(response.getBody().getPage_info().getTotal_pages()).isEqualTo(0);
		assertThat(response.getBody().getPage_info().getHas_next_page()).isFalse();

		verify(cardService).searchCardsWithCriteria(any(CardSearchCriteria.class), eq(20), eq(0));
	}

	// ========================================
	// Card detail endpoints
	// ========================================

	@Test
	@DisplayName("Should map a printing without a set id")
	void shouldMapPrintingWithoutSetId() {
		// Given
		final CardPrinting printing = CardPrinting.builder()
			.id(7L)
			.setId(null)
			.setName(null)
			.setCode(null)
			.collectorNumber("007")
			.releasedAt(LocalDate.of(2022, 9, 9))
			.rarity("common")
			.imageUrl("https://example.com/7.jpg")
			.layout("normal")
			.current(false)
			.build();
		when(this.cardService.getCardPrintings(1L, 10, 0, null))
			.thenReturn(CardPrintingsResult.of(List.of(printing), 1));

		// When
		final ResponseEntity<CardPrintingsResponseDTO> response = this.cardController.getCardPrintings(1, 10, 0,
				null);

		// Then
		assertThat(response.getBody().getItems().get(0).getSet_id()).isNull();
	}

	private static CardPrinting printing(int id, String rarity, boolean current) {
		return CardPrinting.builder()
				.id((long) id)
				.setId(1L)
				.setName("Test Set")
				.setCode("TST")
				.collectorNumber("00" + id)
				.releasedAt(LocalDate.of(2022, 9, 9))
				.rarity(rarity)
				.imageUrl("https://example.com/" + id + ".jpg")
				.layout("split")
				.current(current)
				.build();
	}
}
