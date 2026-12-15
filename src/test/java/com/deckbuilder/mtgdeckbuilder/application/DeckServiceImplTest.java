package com.deckbuilder.mtgdeckbuilder.application;

import com.deckbuilder.mtgdeckbuilder.application.implement.DeckServiceImpl;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CardInDeckRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CardRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.DeckCommanderRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.DeckFolderRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.DeckRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.SetRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.UserRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.CardNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.DeckNotLegalException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.DeckNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidDeckCompositionException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.mapper.DeckEntityMapper;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardInDeckEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckCommanderEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.SetEntity;
import com.deckbuilder.mtgdeckbuilder.model.Actor;
import com.deckbuilder.mtgdeckbuilder.model.Deck;
import com.deckbuilder.mtgdeckbuilder.model.DeckIssue;
import com.deckbuilder.mtgdeckbuilder.model.DeckListResult;
import com.deckbuilder.mtgdeckbuilder.model.DeckIssueCode;
import com.deckbuilder.mtgdeckbuilder.model.DeckReviewDecision;
import com.deckbuilder.mtgdeckbuilder.model.DeckStatus;
import com.deckbuilder.mtgdeckbuilder.model.DeckSummary;
import com.deckbuilder.mtgdeckbuilder.model.DeckSummaryListResult;
import com.deckbuilder.mtgdeckbuilder.model.DeckValidationResult;
import com.deckbuilder.mtgdeckbuilder.model.IssueSeverity;
import com.deckbuilder.mtgdeckbuilder.model.ValidationStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Deck Service Implementation Tests")
class DeckServiceImplTest {

	@Mock
	private DeckRepository deckRepository;

	@Mock
	private DeckEntityMapper deckEntityMapper;

	@Mock
	private CardInDeckRepository cardInDeckRepository;

	@Mock
	private CardRepository cardRepository;

	@Mock
	private SetRepository setRepository;

	@Mock
	private DeckValidationService deckValidationService;

	@Mock
	private DeckCommanderRepository deckCommanderRepository;

	@Mock
	private DeckFolderRepository deckFolderRepository;

	@Mock
	private NotificationService notificationService;

	@Mock
	private UserRepository userRepository;

	@InjectMocks
	private DeckServiceImpl deckService;

	private Deck testDeck;
	private DeckEntity testDeckEntity;
	private CardInDeckEntity testCardInDeck;
	private static final Actor ADMIN = new Actor(1L, "admin", true);

	@BeforeEach
	void setUp() {
		this.testDeck = Deck.builder().id(1L).name("Test Deck").description("A test deck").userId(1L).formatId(1L)
				.isPrivate(false).created(LocalDateTime.now()).modified(LocalDateTime.now()).build();

		this.testDeckEntity = new DeckEntity();
		this.testDeckEntity.setId(1L);
		this.testDeckEntity.setName("Test Deck");
		this.testDeckEntity.setDescription("A test deck");
		this.testDeckEntity.setUserId(1L);
		this.testDeckEntity.setFormatId(1L);
		this.testDeckEntity.setIsPrivate(false);
		this.testDeckEntity.setCreated(LocalDateTime.now());
		this.testDeckEntity.setModified(LocalDateTime.now());

		this.testCardInDeck = CardInDeckEntity.builder().id(1L).deckId(1L).cardId(100L).quantity(2).section("main")
				.build();
	}

	@Test
	@DisplayName("Should build a summary page with section counts")
	void shouldBuildSummaryPageWithSectionCounts() {
		// Given
		this.testDeckEntity.setStatus("published");
		final LocalDateTime created = LocalDateTime.of(2026, 11, 2, 18, 21, 4);
		final LocalDateTime modified = LocalDateTime.of(2026, 12, 7, 10, 2, 44);
		this.testDeckEntity.setCreated(created);
		this.testDeckEntity.setModified(modified);

		final DeckEntity second = new DeckEntity();
		second.setId(2L);
		second.setName("Draft Deck");
		second.setUserId(2L);
		second.setFormatId(2L);
		second.setStatus("draft");
		second.setIsPrivate(true);
		second.setCreated(created);
		second.setModified(modified);

		final Page<DeckEntity> page = new PageImpl<>(List.of(this.testDeckEntity, second),
				PageRequest.of(0, 10), 2);
		when(this.deckRepository.searchVisible(isNull(), isNull(), isNull(), eq(1L), eq(true),
				any(Pageable.class))).thenReturn(page);

		final CardInDeckRepository.SectionCount main = sectionCount(1L, "main", 60L);
		final CardInDeckRepository.SectionCount sideboard = sectionCount(1L, "sideboard", 15L);
		final CardInDeckRepository.SectionCount secondMain = sectionCount(2L, "main", 3L);
		when(this.cardInDeckRepository.sumQuantitiesByDeckIds(List.of(1L, 2L)))
			.thenReturn(List.of(main, sideboard, secondMain));

		// When
		final DeckSummaryListResult result = this.deckService.getSummaryPage(10, 0, null, null, null, ADMIN);

		// Then
		assertThat(result.getTotalCount()).isEqualTo(2);
		assertThat(result.getDecks()).hasSize(2);
		final DeckSummary first = result.getDecks().getFirst();
		assertThat(first.getId()).isEqualTo(1L);
		assertThat(first.getUserId()).isEqualTo(1L);
		assertThat(first.getDeckName()).isEqualTo("Test Deck");
		assertThat(first.getFormatId()).isEqualTo(1L);
		assertThat(first.getStatus()).isEqualTo(DeckStatus.PUBLISHED);
		assertThat(first.getIsPrivate()).isFalse();
		assertThat(first.getCreated()).isEqualTo(created);
		assertThat(first.getModified()).isEqualTo(modified);
		assertThat(first.getMainCount()).isEqualTo(60);
		assertThat(first.getSideboardCount()).isEqualTo(15);
		assertThat(first.getMaybeboardCount()).isZero();
		assertThat(result.getDecks().get(1).getMainCount()).isEqualTo(3);
		assertThat(result.getDecks().get(1).getSideboardCount()).isZero();
		verify(this.cardInDeckRepository).sumQuantitiesByDeckIds(List.of(1L, 2L));
		verify(this.cardInDeckRepository, never()).findByDeckIdIn(anyCollection());
		verifyNoInteractions(this.cardRepository, this.setRepository);
	}

	@Test
	@DisplayName("Should ignore malformed aggregate rows")
	void shouldIgnoreMalformedAggregateRows() {
		// Given
		final Page<DeckEntity> page = new PageImpl<>(List.of(this.testDeckEntity), PageRequest.of(0, 10), 1);
		when(this.deckRepository.searchVisible(isNull(), isNull(), isNull(), eq(1L), eq(true),
				any(Pageable.class))).thenReturn(page);

		final CardInDeckRepository.SectionCount nullDeck = sectionCount(null, "main", 5L);
		final CardInDeckRepository.SectionCount nullSection = sectionCount(1L, null, 4L);
		final CardInDeckRepository.SectionCount nullQuantity = sectionCount(1L, "main", null);
		final CardInDeckRepository.SectionCount valid = sectionCount(1L, "main", 2L);
		when(this.cardInDeckRepository.sumQuantitiesByDeckIds(List.of(1L)))
			.thenReturn(List.of(nullDeck, nullSection, nullQuantity, valid));

		// When
		final DeckSummaryListResult result = this.deckService.getSummaryPage(10, 0, null, null, null, ADMIN);

		// Then
		assertThat(result.getDecks()).singleElement().satisfies(summary -> {
			assertThat(summary.getMainCount()).isEqualTo(2);
			assertThat(summary.getSideboardCount()).isZero();
			assertThat(summary.getMaybeboardCount()).isZero();
		});
	}

	@Test
	@DisplayName("Should skip the aggregate query for an empty summary page")
	void shouldSkipSummaryAggregateForEmptyPage() {
		// Given
		when(this.deckRepository.searchVisible(isNull(), isNull(), isNull(), eq(1L), eq(true),
				any(Pageable.class))).thenReturn(Page.empty(PageRequest.of(0, 10)));

		// When
		final DeckSummaryListResult result = this.deckService.getSummaryPage(10, 0, null, null, null, ADMIN);

		// Then
		assertThat(result.getDecks()).isEmpty();
		assertThat(result.getTotalCount()).isZero();
		verify(this.cardInDeckRepository, never()).sumQuantitiesByDeckIds(anyCollection());
	}

	@Test
	@DisplayName("Should forward the viewer and filters to summary visibility")
	void shouldForwardSummaryFilters() {
		// Given
		when(this.deckRepository.searchVisible(eq(4L), isNull(), eq("draft"), isNull(), eq(false),
				any(Pageable.class))).thenReturn(Page.empty(PageRequest.of(0, 10)));

		// When
		final DeckSummaryListResult result = this.deckService.getSummaryPage(10, 0, 4L, null, DeckStatus.DRAFT, null);

		// Then
		assertThat(result.getDecks()).isEmpty();
		verify(this.deckRepository).searchVisible(4L, null, "draft", null, false, Pageable.ofSize(10));
		verify(this.cardInDeckRepository, never()).sumQuantitiesByDeckIds(anyCollection());
	}

	@Test
	@DisplayName("Should batch validation for pending review summaries")
	void shouldBatchValidationForPendingSummaries() {
		// Given
		this.testDeckEntity.setStatus(DeckStatus.PENDING_REVIEW.getValue());
		final Page<DeckEntity> page = new PageImpl<>(List.of(this.testDeckEntity), PageRequest.of(0, 20), 1);
		when(this.deckRepository.searchVisible(isNull(), isNull(), eq("pending_review"), eq(1L), eq(true),
				any(Pageable.class))).thenReturn(page);
		when(this.cardInDeckRepository.sumQuantitiesByDeckIds(List.of(1L))).thenReturn(List.of());
		final DeckValidationResult validation = validationResult(
				DeckIssue.builder().severity(IssueSeverity.ERROR).code(DeckIssueCode.DECK_TOO_SMALL)
						.message("small").build(),
				DeckIssue.builder().severity(IssueSeverity.WARNING).code(DeckIssueCode.LEGALITY_UNKNOWN)
						.message("unknown").build());
		when(this.deckValidationService.evaluateAll(List.of(this.testDeckEntity)))
			.thenReturn(Map.of(1L, validation));

		// When
		final DeckSummaryListResult result = this.deckService.getSummaryPage(20, 0, null, null,
				DeckStatus.PENDING_REVIEW, ADMIN);

		// Then
		assertThat(result.getDecks()).singleElement().satisfies(summary -> {
			assertThat(summary.getErrorCount()).isEqualTo(1);
			assertThat(summary.getWarningCount()).isEqualTo(1);
		});
		verify(this.deckValidationService).evaluateAll(List.of(this.testDeckEntity));
		verify(this.deckValidationService, never()).evaluate(anyLong());
	}

	@Test
	@DisplayName("Should read only the deck header for access checks")
	void shouldFindHeaderWithoutLoadingContents() {
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);

		final Optional<Deck> result = this.deckService.findHeader(1L);

		assertThat(result).containsSame(this.testDeck);
		verify(this.cardInDeckRepository, never()).findByDeckId(anyLong());
		verify(this.cardRepository, never()).findAllById(any());
		verify(this.deckCommanderRepository, never()).findByDeckId(anyLong());
	}

	@Test
	@DisplayName("Should build a deck and validation from one context")
	void shouldBuildWithValidationFromOneContext() {
		when(this.cardInDeckRepository.findByDeckId(1L)).thenReturn(List.of(this.testCardInDeck));
		when(this.cardRepository.findAllById(any())).thenReturn(List.of());
		when(this.deckCommanderRepository.findByDeckId(1L)).thenReturn(List.of());
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);
		final DeckValidationResult validation = validationResult();
		when(this.deckValidationService.evaluate(any(DeckEntity.class), anyList(), anyMap(), anyList()))
			.thenReturn(validation);

		final DeckService.DeckWithValidation result = this.deckService.buildWithValidation(this.testDeckEntity);

		assertThat(result.deck().getId()).isEqualTo(1L);
		assertThat(result.validation()).isSameAs(validation);
		verify(this.cardInDeckRepository).findByDeckId(1L);
		verify(this.deckValidationService).evaluate(any(DeckEntity.class), anyList(), anyMap(), anyList());
	}

	private static CardInDeckRepository.SectionCount sectionCount(Long deckId, String section, Long quantity) {
		final CardInDeckRepository.SectionCount row = mock(CardInDeckRepository.SectionCount.class);
		lenient().when(row.getDeckId()).thenReturn(deckId);
		lenient().when(row.getSection()).thenReturn(section);
		lenient().when(row.getQuantity()).thenReturn(quantity);
		return row;
	}

	@Test
	@DisplayName("Should get all decks with pagination")
	void shouldGetAllDecks() {
		// Given
		final Deck deck2 = this.testDeck.toBuilder().id(2L).name("Deck 2").build();
		final DeckEntity entity2 = new DeckEntity();
		entity2.setId(2L);
		entity2.setName("Deck 2");

		final Page<DeckEntity> page = new PageImpl<>(Arrays.asList(this.testDeckEntity, entity2));
		when(this.deckRepository.searchVisible(isNull(), isNull(), isNull(), eq(1L), eq(true), any(Pageable.class)))
			.thenReturn(page);
		when(this.cardInDeckRepository.findByDeckIdIn(anyCollection())).thenReturn(List.of(this.testCardInDeck));
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);
		when(this.deckEntityMapper.toModel(entity2)).thenReturn(deck2);

		// When
		final List<Deck> result = this.deckService.getAll(10, 0, null, null, null, ADMIN);

		// Then
		assertThat(result).hasSize(2);
		assertThat(result.get(0).getName()).isEqualTo("Test Deck");
		verify(this.deckRepository).searchVisible(null, null, null, 1L, true, Pageable.ofSize(10));
	}

	@Test
	@DisplayName("Should filter decks by owner, format and status")
	void shouldFilterDecks() {
		// Given
		when(this.deckRepository.searchVisible(eq(5L), eq(2L), eq("published"), eq(1L), eq(true),
				any(Pageable.class))).thenReturn(new PageImpl<>(List.of(this.testDeckEntity)));
		when(this.cardInDeckRepository.findByDeckIdIn(anyCollection())).thenReturn(List.of(this.testCardInDeck));
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);

		// When
		final List<Deck> result = this.deckService.getAll(20, 0, 5L, 2L, DeckStatus.PUBLISHED, ADMIN);

		// Then
		assertThat(result).hasSize(1);
		assertThat(result.getFirst().getName()).isEqualTo("Test Deck");
		assertThat(result.getFirst().getCards()).extracting(Deck.CardInDeck::getCardId).containsExactly(100L);
		verify(this.deckRepository).searchVisible(5L, 2L, "published", 1L, true, Pageable.ofSize(20));
	}

	@Test
	@DisplayName("Should filter decks with a partial filter set")
	void shouldFilterDecksWithPartialFilters() {
		// Given
		when(this.deckRepository.searchVisible(isNull(), isNull(), eq("draft"), eq(1L), eq(true),
				any(Pageable.class))).thenReturn(Page.empty());

		// When
		final List<Deck> result = this.deckService.getAll(20, 0, null, null, DeckStatus.DRAFT, ADMIN);

		// Then
		assertThat(result).isEmpty();
		verify(this.deckRepository).searchVisible(null, null, "draft", 1L, true, Pageable.ofSize(20));
	}

	@Test
	@DisplayName("Should attach the card rows of every listed deck in one query")
	void shouldAttachCardsToListedDecks() {
		// Given
		final DeckEntity entity2 = new DeckEntity();
		entity2.setId(2L);
		entity2.setName("Deck 2");
		final CardInDeckEntity cardOfDeck2 = CardInDeckEntity.builder().id(2L).deckId(2L).cardId(200L).quantity(1)
				.section("main").build();
		final Deck deck2 = this.testDeck.toBuilder().id(2L).name("Deck 2").build();

		when(this.deckRepository.searchVisible(isNull(), isNull(), isNull(), eq(1L), eq(true),
				any(Pageable.class)))
				.thenReturn(new PageImpl<>(Arrays.asList(this.testDeckEntity, entity2)));
		when(this.cardInDeckRepository.findByDeckIdIn(anyCollection()))
				.thenReturn(Arrays.asList(this.testCardInDeck, cardOfDeck2));
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);
		when(this.deckEntityMapper.toModel(entity2)).thenReturn(deck2);

		// When
		final List<Deck> result = this.deckService.getAll(10, 0, null, null, null, ADMIN);

		// Then
		assertThat(result.get(0).getCards()).extracting(Deck.CardInDeck::getCardId).containsExactly(100L);
		assertThat(result.get(1).getCards()).extracting(Deck.CardInDeck::getCardId).containsExactly(200L);
		verify(this.cardInDeckRepository).findByDeckIdIn(anyCollection());
		verify(this.cardInDeckRepository, never()).findByDeckId(anyLong());
	}

	@Test
	@DisplayName("Should not query cards when there are no decks")
	void shouldNotQueryCards_WhenNoDecks() {
		// Given
		when(this.deckRepository.searchVisible(isNull(), isNull(), isNull(), eq(1L), eq(true),
				any(Pageable.class))).thenReturn(Page.empty());

		// When
		final List<Deck> result = this.deckService.getAll(10, 0, null, null, null, ADMIN);

		// Then
		assertThat(result).isEmpty();
		verify(this.cardInDeckRepository, never()).findByDeckIdIn(anyCollection());
	}

	@Test
	@DisplayName("Should find deck by ID when it exists")
	void shouldFindDeckById_WhenExists() {
		// Given
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);

		// When
		final Optional<Deck> result = this.deckService.findById(1L);

		// Then
		assertThat(result).isPresent();
		assertThat(result.get().getId()).isEqualTo(1L);
		assertThat(result.get().getName()).isEqualTo("Test Deck");
		verify(this.deckRepository).findById(1L);
	}

	@Test
	@DisplayName("Should return empty when deck not found by ID")
	void shouldReturnEmpty_WhenDeckNotFound() {
		// Given
		when(this.deckRepository.findById(999L)).thenReturn(Optional.empty());

		// When
		final Optional<Deck> result = this.deckService.findById(999L);

		// Then
		assertThat(result).isEmpty();
		verify(this.deckRepository).findById(999L);
	}

	@Test
	@DisplayName("Should find decks by user ID with pagination")
	void shouldFindDecksByUserId() {
		// Given
		final Page<DeckEntity> page = new PageImpl<>(Collections.singletonList(this.testDeckEntity));
		when(this.deckRepository.findByUserId(eq(1L), any(Pageable.class))).thenReturn(page);
		when(this.cardInDeckRepository.findByDeckIdIn(anyCollection())).thenReturn(List.of(this.testCardInDeck));
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);

		// When
		final List<Deck> result = this.deckService.findByUserId(1L, 10, 0);

		// Then
		assertThat(result).hasSize(1);
		assertThat(result.get(0).getUserId()).isEqualTo(1L);
		assertThat(result.get(0).getCards()).hasSize(1);
		verify(this.deckRepository).findByUserId(eq(1L), any(Pageable.class));
	}

	@Test
	@DisplayName("Should find decks by format ID")
	void shouldFindDecksByFormat() {
		// Given
		when(this.deckRepository.findByFormatId(1L)).thenReturn(Collections.singletonList(this.testDeckEntity));
		when(this.cardInDeckRepository.findByDeckIdIn(anyCollection())).thenReturn(List.of(this.testCardInDeck));
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);

		// When
		final List<Deck> result = this.deckService.findByFormat(1L);

		// Then
		assertThat(result).hasSize(1);
		assertThat(result.get(0).getFormatId()).isEqualTo(1L);
		assertThat(result.get(0).getCards()).hasSize(1);
		verify(this.deckRepository).findByFormatId(1L);
	}

	@Test
	@DisplayName("Should create new deck")
	void shouldCreateDeck() {
		// Given
		final Deck newDeck = this.testDeck.toBuilder().id(null).created(null).modified(null).build();
		when(this.deckEntityMapper.toEntity(any(Deck.class))).thenReturn(this.testDeckEntity);
		when(this.deckRepository.save(any(DeckEntity.class))).thenReturn(this.testDeckEntity);
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);

		// When
		final Deck result = this.deckService.create(newDeck);

		// Then
		assertThat(result).isNotNull();
		assertThat(result.getName()).isEqualTo("Test Deck");
		verify(this.deckRepository).save(any(DeckEntity.class));
	}

	@Test
	@DisplayName("Should set a manual cover only for cards in the deck")
	void shouldSetManualCover() {
		// Given
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.cardInDeckRepository.existsByDeckIdAndCardId(1L, 100L)).thenReturn(true);
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);

		// When
		final Deck result = this.deckService.setCover(1L, 100L);

		// Then
		assertThat(result).isNotNull();
		assertThat(this.testDeckEntity.getCoverCardId()).isEqualTo(100L);
		assertThat(this.testDeckEntity.isCoverManual()).isTrue();
	}

	@Test
	@DisplayName("Should reject a cover card that is not in the deck")
	void shouldRejectCoverOutsideDeck() {
		// Given
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.cardInDeckRepository.existsByDeckIdAndCardId(1L, 999L)).thenReturn(false);

		// When/Then
		assertThatThrownBy(() -> this.deckService.setCover(1L, 999L))
				.isInstanceOf(InvalidDeckCompositionException.class)
				.hasMessageContaining("Cover card must belong to the deck");
	}

	@Test
	@DisplayName("Should clear a manual cover and restore the derived one")
	void shouldClearManualCover() {
		// Given
		this.testDeckEntity.setCoverCardId(100L);
		this.testDeckEntity.setCoverManual(true);
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.cardInDeckRepository.findLatestNonLandMainCard(1L)).thenReturn(List.of(200L));
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);

		// When
		this.deckService.setCover(1L, null);

		// Then
		assertThat(this.testDeckEntity.isCoverManual()).isFalse();
		assertThat(this.testDeckEntity.getCoverCardId()).isEqualTo(200L);
	}

	@Test
	@DisplayName("Should duplicate a deck with its cards and commanders")
	void shouldDuplicateDeck() {
		// Given
		this.testDeckEntity.setDescription("Source");
		this.testDeckEntity.setTournament("FNM");
		final CardInDeckEntity main = CardInDeckEntity.builder().id(10L).deckId(1L).cardId(100L).quantity(4)
				.section("main").finish("nonfoil").build();
		final CardInDeckEntity side = CardInDeckEntity.builder().id(11L).deckId(1L).cardId(200L).quantity(2)
				.section("sideboard").finish("foil").build();
		final Deck created = this.testDeck.toBuilder().id(9L).name("Copy of Test Deck").build();
		final DeckServiceImpl service = spy(this.deckService);
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.cardInDeckRepository.findByDeckId(1L)).thenReturn(List.of(main, side));
		when(this.deckCommanderRepository.findByDeckId(1L)).thenReturn(List.of(new DeckCommanderEntity(1L, 100L)));
		doReturn(new DeckService.DeckWithValidation(created, null)).when(service)
			.createWithValidation(any(Deck.class));

		// When
		final Deck result = service.duplicate(1L, null, 7L);

		// Then
		assertThat(result).isSameAs(created);
		final ArgumentCaptor<Deck> captor = ArgumentCaptor.forClass(Deck.class);
		verify(service).createWithValidation(captor.capture());
		final Deck copy = captor.getValue();
		assertThat(copy.getName()).isEqualTo("Copy of Test Deck");
		assertThat(copy.getUserId()).isEqualTo(7L);
		assertThat(copy.getParentDeckId()).isEqualTo(1L);
		assertThat(copy.getIsPrivate()).isTrue();
		assertThat(copy.getDescription()).isEqualTo("Source");
		assertThat(copy.getTournament()).isEqualTo("FNM");
		assertThat(copy.getCards()).extracting(Deck.CardInDeck::getCardId).containsExactly(100L, 200L);
		assertThat(copy.getCards()).extracting(Deck.CardInDeck::getFinish).containsExactly("nonfoil", "foil");
		assertThat(copy.getCommanderCardIds()).containsExactly(100L);
	}

	@Test
	@DisplayName("Should accept a custom name when duplicating a deck")
	void shouldDuplicateDeckWithCustomName() {
		// Given
		final DeckServiceImpl service = spy(this.deckService);
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.cardInDeckRepository.findByDeckId(1L)).thenReturn(List.of());
		when(this.deckCommanderRepository.findByDeckId(1L)).thenReturn(List.of());
		doReturn(new DeckService.DeckWithValidation(this.testDeck, null)).when(service)
			.createWithValidation(any(Deck.class));

		// When
		service.duplicate(1L, "  My Copy  ", 7L);

		// Then
		final ArgumentCaptor<Deck> captor = ArgumentCaptor.forClass(Deck.class);
		verify(service).createWithValidation(captor.capture());
		assertThat(captor.getValue().getName()).isEqualTo("My Copy");
	}

	@Test
	@DisplayName("Should truncate a generated name that exceeds the deck name limit")
	void shouldTruncateLongGeneratedName() {
		// Given
		final String sourceName = "x".repeat(100);
		this.testDeckEntity.setName(sourceName);
		final DeckServiceImpl service = spy(this.deckService);
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.cardInDeckRepository.findByDeckId(1L)).thenReturn(List.of());
		when(this.deckCommanderRepository.findByDeckId(1L)).thenReturn(List.of());
		doReturn(new DeckService.DeckWithValidation(this.testDeck, null)).when(service)
			.createWithValidation(any(Deck.class));

		// When
		service.duplicate(1L, null, 7L);

		// Then
		final ArgumentCaptor<Deck> captor = ArgumentCaptor.forClass(Deck.class);
		verify(service).createWithValidation(captor.capture());
		assertThat(captor.getValue().getName()).isEqualTo("Copy of " + "x".repeat(92));
		assertThat(captor.getValue().getCards()).isEmpty();
		assertThat(captor.getValue().getCommanderCardIds()).isEmpty();
	}

	@Test
	@DisplayName("Should truncate a custom copy name longer than the limit")
	void shouldTruncateLongCustomName() {
		// Given
		final DeckServiceImpl service = spy(this.deckService);
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.cardInDeckRepository.findByDeckId(1L)).thenReturn(List.of());
		when(this.deckCommanderRepository.findByDeckId(1L)).thenReturn(List.of());
		doReturn(new DeckService.DeckWithValidation(this.testDeck, null)).when(service)
			.createWithValidation(any(Deck.class));

		// When
		service.duplicate(1L, "y".repeat(120), 7L);

		// Then
		final ArgumentCaptor<Deck> captor = ArgumentCaptor.forClass(Deck.class);
		verify(service).createWithValidation(captor.capture());
		assertThat(captor.getValue().getName()).hasSize(100);
	}

	@Test
	@DisplayName("Should ignore a blank requested name")
	void shouldIgnoreBlankRequestedName() {
		// Given
		this.testDeckEntity.setName("Source");
		final DeckServiceImpl service = spy(this.deckService);
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.cardInDeckRepository.findByDeckId(1L)).thenReturn(List.of());
		when(this.deckCommanderRepository.findByDeckId(1L)).thenReturn(List.of());
		doReturn(new DeckService.DeckWithValidation(this.testDeck, null)).when(service)
			.createWithValidation(any(Deck.class));

		// When
		service.duplicate(1L, "   ", 7L);

		// Then
		final ArgumentCaptor<Deck> captor = ArgumentCaptor.forClass(Deck.class);
		verify(service).createWithValidation(captor.capture());
		assertThat(captor.getValue().getName()).isEqualTo("Copy of Source");
	}

	@Test
	@DisplayName("Should use a neutral base name when the source name is blank")
	void shouldUseNeutralBaseNameForBlankSource() {
		// Given
		this.testDeckEntity.setName("   ");
		final DeckServiceImpl service = spy(this.deckService);
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.cardInDeckRepository.findByDeckId(1L)).thenReturn(List.of());
		when(this.deckCommanderRepository.findByDeckId(1L)).thenReturn(List.of());
		doReturn(new DeckService.DeckWithValidation(this.testDeck, null)).when(service)
			.createWithValidation(any(Deck.class));

		// When
		service.duplicate(1L, null, 7L);

		// Then
		final ArgumentCaptor<Deck> captor = ArgumentCaptor.forClass(Deck.class);
		verify(service).createWithValidation(captor.capture());
		assertThat(captor.getValue().getName()).isEqualTo("Copy of Deck");
	}

	@Test
	@DisplayName("Should use a neutral base name when the source name is null")
	void shouldUseNeutralBaseNameForNullSource() {
		// Given
		this.testDeckEntity.setName(null);
		final DeckServiceImpl service = spy(this.deckService);
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.cardInDeckRepository.findByDeckId(1L)).thenReturn(List.of());
		when(this.deckCommanderRepository.findByDeckId(1L)).thenReturn(List.of());
		doReturn(new DeckService.DeckWithValidation(this.testDeck, null)).when(service)
			.createWithValidation(any(Deck.class));

		// When
		service.duplicate(1L, null, 7L);

		// Then
		final ArgumentCaptor<Deck> captor = ArgumentCaptor.forClass(Deck.class);
		verify(service).createWithValidation(captor.capture());
		assertThat(captor.getValue().getName()).isEqualTo("Copy of Deck");
	}

	@Test
	@DisplayName("Should throw when duplicating a deck that does not exist")
	void shouldThrowWhenDuplicatingMissingDeck() {
		// Given
		final DeckServiceImpl service = spy(this.deckService);
		when(this.deckRepository.findById(999L)).thenReturn(Optional.empty());

		// When/Then
		assertThatThrownBy(() -> service.duplicate(999L, null, 7L))
				.isInstanceOf(DeckNotFoundException.class)
				.hasMessageContaining("Deck not found with id: 999");
		verify(service, never()).createWithValidation(any(Deck.class));
	}

	@Test
	@DisplayName("Should persist deck contents when creating a deck")
	void shouldPersistDeckContents_WhenCreatingDeck() {
		// Given
		final Deck.CardInDeck mainCard = new Deck.CardInDeck(null, 10L, null, 2, "main", null);
		final Deck.CardInDeck sideCard = new Deck.CardInDeck(null, 10L, null, 1, "sideboard", null);
		final Deck newDeck = this.testDeck.toBuilder().id(null).created(null).modified(null)
				.cards(List.of(mainCard, sideCard)).build();

		when(this.deckEntityMapper.toEntity(any(Deck.class))).thenReturn(this.testDeckEntity);
		when(this.deckRepository.save(any(DeckEntity.class))).thenReturn(this.testDeckEntity);
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);

		// When
		this.deckService.create(newDeck);

		// Then
		verify(this.cardInDeckRepository).deleteByDeckId(1L);
		final ArgumentCaptor<CardInDeckEntity> captor = ArgumentCaptor.forClass(CardInDeckEntity.class);
		verify(this.cardInDeckRepository, times(2)).save(captor.capture());
		assertThat(captor.getAllValues()).allMatch(card -> card.getDeckId().equals(1L));
		assertThat(captor.getAllValues()).extracting(CardInDeckEntity::getSection)
				.containsExactlyInAnyOrder("main", "sideboard");
	}

	@Test
	@DisplayName("Should merge duplicate cards of the same section when creating a deck")
	void shouldMergeDuplicateCards_WhenCreatingDeck() {
		// Given
		final Deck.CardInDeck first = new Deck.CardInDeck(null, 10L, null, 2, "main", null);
		final Deck.CardInDeck duplicate = new Deck.CardInDeck(null, 10L, null, 3, null);
		final Deck newDeck = this.testDeck.toBuilder().id(null).created(null).modified(null)
				.cards(List.of(first, duplicate)).build();

		when(this.deckEntityMapper.toEntity(any(Deck.class))).thenReturn(this.testDeckEntity);
		when(this.deckRepository.save(any(DeckEntity.class))).thenReturn(this.testDeckEntity);
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);

		// When
		this.deckService.create(newDeck);

		// Then
		final ArgumentCaptor<CardInDeckEntity> captor = ArgumentCaptor.forClass(CardInDeckEntity.class);
		verify(this.cardInDeckRepository).save(captor.capture());
		assertThat(captor.getValue().getSection()).isEqualTo("main");
		assertThat(captor.getValue().getQuantity()).isEqualTo(5);
	}

	@Test
	@DisplayName("Should persist commanders when creating a deck")
	void shouldPersistCommanders_WhenCreatingDeck() {
		// Given
		final Deck newDeck = this.testDeck.toBuilder().id(null).created(null).modified(null)
				.commanderCardIds(List.of(100L, 200L)).build();
		when(this.deckEntityMapper.toEntity(any(Deck.class))).thenReturn(this.testDeckEntity);
		when(this.deckRepository.save(any(DeckEntity.class))).thenReturn(this.testDeckEntity);
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);

		// When
		this.deckService.create(newDeck);

		// Then
		verify(this.deckCommanderRepository).deleteByDeckId(1L);
		verify(this.deckCommanderRepository).save(new DeckCommanderEntity(1L, 100L));
		verify(this.deckCommanderRepository).save(new DeckCommanderEntity(1L, 200L));
	}

	@Test
	@DisplayName("Should replace commanders when updating a deck")
	void shouldReplaceCommanders_WhenUpdatingDeck() {
		// Given
		final Deck update = this.testDeck.toBuilder().id(1L).commanderCardIds(List.of(200L, 300L)).build();
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.deckRepository.save(any(DeckEntity.class))).thenReturn(this.testDeckEntity);
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);

		// When
		this.deckService.update(1L, update);

		// Then
		verify(this.deckCommanderRepository).deleteByDeckId(1L);
		verify(this.deckCommanderRepository).save(new DeckCommanderEntity(1L, 200L));
		verify(this.deckCommanderRepository).save(new DeckCommanderEntity(1L, 300L));
	}

	@Test
	@DisplayName("Should preserve commanders when the update omits them")
	void shouldPreserveCommanders_WhenUpdateOmitsThem() {
		// Given
		final Deck update = this.testDeck.toBuilder().id(1L).commanderCardIds(null).build();
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.deckRepository.save(any(DeckEntity.class))).thenReturn(this.testDeckEntity);
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);

		// When
		this.deckService.update(1L, update);

		// Then
		verify(this.deckCommanderRepository, never()).deleteByDeckId(anyLong());
		verify(this.deckCommanderRepository, never()).save(any(DeckCommanderEntity.class));
	}

	@Test
	@DisplayName("Should reject a null commander id")
	void shouldRejectNullCommanderId() {
		// Given
		final Deck newDeck = this.testDeck.toBuilder().id(null).created(null).modified(null)
				.commanderCardIds(Collections.singletonList(null)).build();
		when(this.deckEntityMapper.toEntity(any(Deck.class))).thenReturn(this.testDeckEntity);
		when(this.deckRepository.save(any(DeckEntity.class))).thenReturn(this.testDeckEntity);

		// When/Then
		assertThatThrownBy(() -> this.deckService.create(newDeck))
				.isInstanceOf(InvalidDeckCompositionException.class)
				.hasMessageContaining("Commander card ids must not be null");
		verify(this.deckCommanderRepository, never()).save(any(DeckCommanderEntity.class));
	}

	@Test
	@DisplayName("Should attach the commanders of every listed deck in one query")
	void shouldAttachCommandersToListedDecks() {
		// Given
		final DeckEntity entity2 = new DeckEntity();
		entity2.setId(2L);
		entity2.setName("Deck 2");
		final Deck deck2 = this.testDeck.toBuilder().id(2L).name("Deck 2").build();

		when(this.deckRepository.searchVisible(isNull(), isNull(), isNull(), eq(1L), eq(true),
				any(Pageable.class)))
				.thenReturn(new PageImpl<>(Arrays.asList(this.testDeckEntity, entity2)));
		when(this.cardInDeckRepository.findByDeckIdIn(anyCollection())).thenReturn(List.of());
		when(this.deckCommanderRepository.findByDeckIdIn(anyCollection()))
				.thenReturn(List.of(new DeckCommanderEntity(1L, 10L), new DeckCommanderEntity(1L, 5L)));
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);
		when(this.deckEntityMapper.toModel(entity2)).thenReturn(deck2);

		// When
		final List<Deck> result = this.deckService.getAll(10, 0, null, null, null, ADMIN);

		// Then
		assertThat(result.get(0).getCommanderCardIds()).containsExactly(5L, 10L);
		assertThat(result.get(1).getCommanderCardIds()).isEmpty();
		verify(this.deckCommanderRepository).findByDeckIdIn(anyCollection());
	}

	@Test
	@DisplayName("Should reject an unknown section when creating a deck")
	void shouldRejectUnknownSection_WhenCreatingDeck() {
		// Given
		final Deck newDeck = this.testDeck.toBuilder().id(null).created(null).modified(null)
				.cards(List.of(new Deck.CardInDeck(null, 10L, null, 1, "graveyard"))).build();
		when(this.deckEntityMapper.toEntity(any(Deck.class))).thenReturn(this.testDeckEntity);
		when(this.deckRepository.save(any(DeckEntity.class))).thenReturn(this.testDeckEntity);

		// When / Then
		assertThatThrownBy(() -> this.deckService.create(newDeck))
				.isInstanceOf(InvalidDeckCompositionException.class)
				.hasMessageContaining("Invalid section");
		verify(this.cardInDeckRepository, never()).save(any(CardInDeckEntity.class));
	}

	@Test
	@DisplayName("Should reject a deck row without a card id")
	void shouldRejectMissingCardId_WhenCreatingDeck() {
		// Given
		final Deck newDeck = this.testDeck.toBuilder().id(null).created(null).modified(null)
				.cards(List.of(new Deck.CardInDeck(null, null, null, 1, "main", null))).build();
		when(this.deckEntityMapper.toEntity(any(Deck.class))).thenReturn(this.testDeckEntity);
		when(this.deckRepository.save(any(DeckEntity.class))).thenReturn(this.testDeckEntity);

		// When / Then
		assertThatThrownBy(() -> this.deckService.create(newDeck))
				.isInstanceOf(InvalidDeckCompositionException.class)
				.hasMessageContaining("Card id is required");
	}

	@Test
	@DisplayName("Should reject a non-positive quantity when creating a deck")
	void shouldRejectInvalidQuantity_WhenCreatingDeck() {
		// Given
		final Deck newDeck = this.testDeck.toBuilder().id(null).created(null).modified(null)
				.cards(List.of(new Deck.CardInDeck(null, 10L, null, 0, "main", null))).build();
		when(this.deckEntityMapper.toEntity(any(Deck.class))).thenReturn(this.testDeckEntity);
		when(this.deckRepository.save(any(DeckEntity.class))).thenReturn(this.testDeckEntity);

		// When / Then
		assertThatThrownBy(() -> this.deckService.create(newDeck))
				.isInstanceOf(InvalidDeckCompositionException.class)
				.hasMessageContaining("Quantity must be greater than 0");
	}

	@Test
	@DisplayName("Should reject a quantity above the per-row limit when creating a deck")
	void shouldRejectQuantityAboveLimit_WhenCreatingDeck() {
		// Given
		final Deck newDeck = this.testDeck.toBuilder().id(null).created(null).modified(null)
				.cards(List.of(new Deck.CardInDeck(null, 10L, null, 10_000, "main", null))).build();
		when(this.deckEntityMapper.toEntity(any(Deck.class))).thenReturn(this.testDeckEntity);
		when(this.deckRepository.save(any(DeckEntity.class))).thenReturn(this.testDeckEntity);

		// When / Then
		assertThatThrownBy(() -> this.deckService.create(newDeck))
				.isInstanceOf(InvalidDeckCompositionException.class)
				.hasMessageContaining("at most 9999");
	}

	@Test
	@DisplayName("Should keep existing deck contents when the payload omits them")
	void shouldKeepDeckContents_WhenUpdateOmitsThem() {
		// Given
		final Deck updatedDeck = this.testDeck.toBuilder().name("Updated Deck").cards(null).build();
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.deckRepository.save(any(DeckEntity.class))).thenReturn(this.testDeckEntity);
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(updatedDeck);

		// When
		this.deckService.update(1L, updatedDeck);

		// Then
		verify(this.cardInDeckRepository, never()).deleteByDeckId(anyLong());
	}

	@Test
	@DisplayName("Should update existing deck")
	void shouldUpdateDeck_WhenExists() {
		// Given
		final Deck updatedDeck = this.testDeck.toBuilder().name("Updated Deck").build();
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.deckRepository.save(any(DeckEntity.class))).thenReturn(this.testDeckEntity);
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(updatedDeck);

		// When
		final Deck result = this.deckService.update(1L, updatedDeck);

		// Then
		assertThat(result).isNotNull();
		assertThat(result.getName()).isEqualTo("Updated Deck");
		verify(this.deckRepository).findById(1L);
		verify(this.deckRepository).save(any(DeckEntity.class));
	}

	@Test
	@DisplayName("Should preserve privacy when the update omits it")
	void shouldPreservePrivacy_WhenUpdateOmitsIt() {
		// Given
		this.testDeckEntity.setIsPrivate(false);
		final Deck update = this.testDeck.toBuilder().isPrivate(null).build();
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.deckRepository.save(any(DeckEntity.class))).thenReturn(this.testDeckEntity);
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);

		// When
		this.deckService.update(1L, update);

		// Then
		final ArgumentCaptor<Deck> captor = ArgumentCaptor.forClass(Deck.class);
		verify(this.deckEntityMapper).updateEntity(captor.capture(), any(DeckEntity.class));
		assertThat(captor.getValue().getIsPrivate()).isFalse();
	}

	@Test
	@DisplayName("Should throw exception when updating non-existent deck")
	void shouldThrowException_WhenUpdatingNonExistentDeck() {
		// Given
		when(this.deckRepository.findById(999L)).thenReturn(Optional.empty());

		// When/Then
		assertThatThrownBy(() -> this.deckService.update(999L, this.testDeck)).isInstanceOf(DeckNotFoundException.class)
				.hasMessageContaining("Deck not found with id: 999");

		verify(this.deckRepository).findById(999L);
		verify(this.deckRepository, never()).save(any());
	}

	@Test
	@DisplayName("Should delete deck by ID when it exists")
	void shouldDeleteDeck_WhenExists() {
		// Given
		when(this.deckRepository.existsById(1L)).thenReturn(true);
		doNothing().when(this.deckRepository).deleteById(1L);

		// When
		final boolean result = this.deckService.deleteById(1L);

		// Then
		assertThat(result).isTrue();
		verify(this.deckRepository).existsById(1L);
		verify(this.deckRepository).deleteById(1L);
	}

	@Test
	@DisplayName("Should return false when deleting non-existent deck")
	void shouldReturnFalse_WhenDeletingNonExistentDeck() {
		// Given
		when(this.deckRepository.existsById(999L)).thenReturn(false);

		// When
		final boolean result = this.deckService.deleteById(999L);

		// Then
		assertThat(result).isFalse();
		verify(this.deckRepository).existsById(999L);
		verify(this.deckRepository, never()).deleteById(any());
	}

	// ==================== LIFECYCLE TESTS ====================

	@Test
	@DisplayName("Should delegate validation to the validation service")
	void shouldValidateDeck() {
		// Given
		final DeckValidationResult expected = validationResult();
		when(this.deckValidationService.evaluate(1L)).thenReturn(expected);

		// When
		final DeckValidationResult result = this.deckService.validate(1L);

		// Then
		assertThat(result).isSameAs(expected);
		verify(this.deckValidationService).evaluate(1L);
	}

	@Test
	@DisplayName("Should refuse to edit a published deck")
	void shouldRefuseEditingPublishedDeck() {
		// Given
		this.testDeckEntity.setStatus(DeckStatus.PUBLISHED.getValue());
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(this.testDeckEntity));

		// When/Then
		assertThatThrownBy(() -> this.deckService.update(1L, this.testDeck))
				.isInstanceOf(InvalidDeckCompositionException.class)
				.hasMessageContaining("read-only");
		verify(this.deckRepository, never()).save(any());
	}

	@Test
	@DisplayName("Should refuse to add or remove cards on a published deck")
	void shouldRefuseCardChangesOnPublishedDeck() {
		// Given
		when(this.deckRepository.existsById(1L)).thenReturn(true);
		when(this.deckRepository.findStatusById(1L)).thenReturn(Optional.of(DeckStatus.PUBLISHED.getValue()));

		// When/Then
		assertThatThrownBy(() -> this.deckService.addCard(1L, 100L, 1, "main", null))
				.isInstanceOf(InvalidDeckCompositionException.class)
				.hasMessageContaining("read-only");
		assertThatThrownBy(() -> this.deckService.removeCard(1L, 100L, 1, "main", null))
				.isInstanceOf(InvalidDeckCompositionException.class)
				.hasMessageContaining("read-only");
	}

	@Test
	@DisplayName("Should submit a legal draft for review")
	void shouldSubmitLegalDeck() {
		// Given
		this.testDeckEntity.setStatus(DeckStatus.DRAFT.getValue());
		when(this.deckValidationService.evaluate(any(DeckEntity.class), anyList(), anyMap(), anyList())).thenReturn(validationResult());
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.deckRepository.save(any(DeckEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);

		// When
		this.deckService.submitForReview(1L);

		// Then
		final ArgumentCaptor<DeckEntity> captor = ArgumentCaptor.forClass(DeckEntity.class);
		verify(this.deckRepository).save(captor.capture());
		assertThat(captor.getValue().getStatus()).isEqualTo(DeckStatus.PENDING_REVIEW.getValue());
		assertThat(captor.getValue().getSubmittedAt()).isNotNull();
		assertThat(captor.getValue().getPublishedAt()).isNull();
	}

	@Test
	@DisplayName("Should submit a deck that only has warnings")
	void shouldSubmitDeckWithWarnings() {
		// Given
		final DeckIssue warning = DeckIssue.builder()
				.severity(IssueSeverity.WARNING)
				.code(DeckIssueCode.LEGALITY_UNKNOWN)
				.message("Unknown legality")
				.build();
		this.testDeckEntity.setStatus(DeckStatus.DRAFT.getValue());
		when(this.deckValidationService.evaluate(any(DeckEntity.class), anyList(), anyMap(), anyList())).thenReturn(validationResult(warning));
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.deckRepository.save(any(DeckEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);

		// When
		this.deckService.submitForReview(1L);

		// Then
		assertThat(this.testDeckEntity.getStatus()).isEqualTo(DeckStatus.PENDING_REVIEW.getValue());
		verify(this.deckRepository).save(any(DeckEntity.class));
	}

	@Test
	@DisplayName("Should reject submitting a deck with errors")
	void shouldRejectSubmittingIllegalDeck() {
		// Given
		final DeckIssue error = DeckIssue.builder()
				.severity(IssueSeverity.ERROR)
				.code(DeckIssueCode.CARD_BANNED)
				.message("Black Lotus is banned")
				.build();
		final DeckValidationResult illegal = validationResult(error);
		this.testDeckEntity.setStatus(DeckStatus.DRAFT.getValue());
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.deckValidationService.evaluate(any(DeckEntity.class), anyList(), anyMap(), anyList())).thenReturn(illegal);

		// When/Then
		assertThatThrownBy(() -> this.deckService.submitForReview(1L))
				.isInstanceOf(DeckNotLegalException.class)
				.hasMessageContaining("1 blocking issue");
		verify(this.deckRepository, never()).save(any());
	}

	@Test
	@DisplayName("Should refuse to submit a deck that is not draft")
	void shouldRefuseSubmittingNonDraftDeck() {
		// Given
		this.testDeckEntity.setStatus(DeckStatus.PENDING_REVIEW.getValue());
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(this.testDeckEntity));

		// When/Then
		assertThatThrownBy(() -> this.deckService.submitForReview(1L))
				.isInstanceOf(InvalidDeckCompositionException.class)
				.hasMessageContaining("Only draft decks");
	}

	@Test
	@DisplayName("Should approve a pending deck and notify the owner")
	void shouldApprovePendingDeck() {
		// Given
		this.testDeckEntity.setStatus(DeckStatus.PENDING_REVIEW.getValue());
		this.testDeckEntity.setSubmittedAt(LocalDateTime.now());
		when(this.deckValidationService.evaluate(any(DeckEntity.class), anyList(), anyMap(), anyList())).thenReturn(validationResult());
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.deckRepository.save(any(DeckEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);

		// When
		this.deckService.review(1L, DeckReviewDecision.APPROVE, "Looks good", 7L);

		// Then
		assertThat(this.testDeckEntity.getStatus()).isEqualTo(DeckStatus.PUBLISHED.getValue());
		assertThat(this.testDeckEntity.getPublishedAt()).isNotNull();
		assertThat(this.testDeckEntity.getSubmittedAt()).isNull();
		assertThat(this.testDeckEntity.getReviewedBy()).isEqualTo(7L);
		assertThat(this.testDeckEntity.getIsPrivate()).isFalse();
		verify(this.notificationService).notifyReview(1L, 1L, DeckReviewDecision.APPROVE, "Looks good");
	}

	@Test
	@DisplayName("Should reject a pending deck with a note and notify the owner")
	void shouldRejectPendingDeck() {
		// Given
		this.testDeckEntity.setStatus(DeckStatus.PENDING_REVIEW.getValue());
		when(this.deckValidationService.evaluate(any(DeckEntity.class), anyList(), anyMap(), anyList())).thenReturn(validationResult());
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.deckRepository.save(any(DeckEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);

		// When
		this.deckService.review(1L, DeckReviewDecision.REJECT, "  Fix the mana base  ", 7L);

		// Then
		assertThat(this.testDeckEntity.getStatus()).isEqualTo(DeckStatus.DRAFT.getValue());
		assertThat(this.testDeckEntity.getPublishedAt()).isNull();
		assertThat(this.testDeckEntity.getReviewNote()).isEqualTo("Fix the mana base");
		verify(this.notificationService).notifyReview(1L, 1L, DeckReviewDecision.REJECT, "Fix the mana base");
	}

	@Test
	@DisplayName("Should reject an illegal pending deck instead of blocking the queue")
	void shouldRejectIllegalPendingDeck() {
		// Given
		final DeckIssue error = DeckIssue.builder()
				.severity(IssueSeverity.ERROR)
				.code(DeckIssueCode.CARD_BANNED)
				.message("Banned card")
				.build();
		this.testDeckEntity.setStatus(DeckStatus.PENDING_REVIEW.getValue());
		when(this.deckValidationService.evaluate(any(DeckEntity.class), anyList(), anyMap(), anyList())).thenReturn(validationResult(error));
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.deckRepository.save(any(DeckEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);

		// When
		this.deckService.review(1L, DeckReviewDecision.REJECT, "Illegal", 7L);

		// Then
		assertThat(this.testDeckEntity.getStatus()).isEqualTo(DeckStatus.DRAFT.getValue());
		verify(this.notificationService).notifyReview(1L, 1L, DeckReviewDecision.REJECT, "Illegal");
	}

	@Test
	@DisplayName("Should refuse to approve an illegal pending deck")
	void shouldRefuseApprovingIllegalPendingDeck() {
		// Given
		final DeckIssue error = DeckIssue.builder()
				.severity(IssueSeverity.ERROR)
				.code(DeckIssueCode.CARD_BANNED)
				.message("Banned card")
				.build();
		this.testDeckEntity.setStatus(DeckStatus.PENDING_REVIEW.getValue());
		when(this.deckValidationService.evaluate(any(DeckEntity.class), anyList(), anyMap(), anyList())).thenReturn(validationResult(error));
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(this.testDeckEntity));

		// When/Then
		assertThatThrownBy(() -> this.deckService.review(1L, DeckReviewDecision.APPROVE, null, 7L))
				.isInstanceOf(DeckNotLegalException.class);
		verify(this.notificationService, never()).notifyReview(any(), any(), any(), any());
	}

	@Test
	@DisplayName("Should approve a pending deck without a note")
	void shouldApproveWithoutNote() {
		// Given
		this.testDeckEntity.setStatus(DeckStatus.PENDING_REVIEW.getValue());
		when(this.deckValidationService.evaluate(any(DeckEntity.class), anyList(), anyMap(), anyList())).thenReturn(validationResult());
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.deckRepository.save(any(DeckEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);

		// When
		this.deckService.review(1L, DeckReviewDecision.APPROVE, null, 7L);

		// Then
		assertThat(this.testDeckEntity.getReviewNote()).isNull();
		verify(this.notificationService).notifyReview(1L, 1L, DeckReviewDecision.APPROVE, null);
	}

	@Test
	@DisplayName("Should store a blank approval note as null")
	void shouldStoreBlankApprovalNoteAsNull() {
		// Given
		this.testDeckEntity.setStatus(DeckStatus.PENDING_REVIEW.getValue());
		when(this.deckValidationService.evaluate(any(DeckEntity.class), anyList(), anyMap(), anyList())).thenReturn(validationResult());
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.deckRepository.save(any(DeckEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);

		// When
		this.deckService.review(1L, DeckReviewDecision.APPROVE, "   ", 7L);

		// Then
		assertThat(this.testDeckEntity.getReviewNote()).isNull();
	}

	@Test
	@DisplayName("Should require a note when rejecting without one")
	void shouldRequireNoteWhenRejectingNull() {
		// Given
		this.testDeckEntity.setStatus(DeckStatus.PENDING_REVIEW.getValue());
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(this.testDeckEntity));

		// When/Then
		assertThatThrownBy(() -> this.deckService.review(1L, DeckReviewDecision.REJECT, null, 7L))
				.isInstanceOf(InvalidDeckCompositionException.class)
				.hasMessageContaining("rejection note");
	}

	@Test
	@DisplayName("Should treat a blank finish as nonfoil")
	void shouldTreatBlankFinishAsNonfoil() {
		// Given
		when(this.deckRepository.existsById(1L)).thenReturn(true);
		when(this.cardRepository.existsById(100L)).thenReturn(true);
		when(this.cardInDeckRepository.findByDeckIdAndCardIdAndSectionAndFinish(1L, 100L, "main", "nonfoil"))
				.thenReturn(Optional.empty());
		when(this.cardInDeckRepository.save(any(CardInDeckEntity.class))).thenReturn(this.testCardInDeck);
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);

		// When
		this.deckService.addCard(1L, 100L, 1, "main", "  ");

		// Then
		verify(this.cardInDeckRepository).findByDeckIdAndCardIdAndSectionAndFinish(1L, 100L, "main", "nonfoil");
	}

	@Test
	@DisplayName("Should require a note when rejecting")
	void shouldRequireNoteWhenRejecting() {
		// Given
		this.testDeckEntity.setStatus(DeckStatus.PENDING_REVIEW.getValue());
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(this.testDeckEntity));

		// When/Then
		assertThatThrownBy(() -> this.deckService.review(1L, DeckReviewDecision.REJECT, "   ", 7L))
				.isInstanceOf(InvalidDeckCompositionException.class)
				.hasMessageContaining("rejection note");
		verify(this.notificationService, never()).notifyReview(any(), any(), any(), any());
	}

	@Test
	@DisplayName("Should refuse to review a deck that is not pending")
	void shouldRefuseReviewingNonPendingDeck() {
		// Given
		this.testDeckEntity.setStatus(DeckStatus.DRAFT.getValue());
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(this.testDeckEntity));

		// When/Then
		assertThatThrownBy(() -> this.deckService.review(1L, DeckReviewDecision.APPROVE, null, 7L))
				.isInstanceOf(InvalidDeckCompositionException.class)
				.hasMessageContaining("not pending review");
	}

	@Test
	@DisplayName("Should return a pending deck to draft")
	void shouldUnpublishDeck() {
		// Given
		this.testDeckEntity.setStatus(DeckStatus.PENDING_REVIEW.getValue());
		this.testDeckEntity.setSubmittedAt(LocalDateTime.now());
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.deckRepository.save(any(DeckEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);

		// When
		this.deckService.unpublish(1L);

		// Then
		final ArgumentCaptor<DeckEntity> captor = ArgumentCaptor.forClass(DeckEntity.class);
		verify(this.deckRepository).save(captor.capture());
		assertThat(captor.getValue().getStatus()).isEqualTo(DeckStatus.DRAFT.getValue());
		assertThat(captor.getValue().getPublishedAt()).isNull();
		assertThat(captor.getValue().getSubmittedAt()).isNull();
	}

	@Test
	@DisplayName("Should throw when submitting a non-existent deck")
	void shouldThrowWhenSubmittingNonExistentDeck() {
		// Given
		when(this.deckRepository.findById(999L)).thenReturn(Optional.empty());

		// When/Then
		assertThatThrownBy(() -> this.deckService.submitForReview(999L))
				.isInstanceOf(DeckNotFoundException.class);
		verify(this.deckRepository, never()).save(any());
	}

	// ==================== ADD CARD TESTS ====================

	@Test
	@DisplayName("Should add new card to deck section")
	void shouldAddNewCardToDeck() {
		// Given
		final Long deckId = 1L;
		final Long cardId = 100L;
		final int quantity = 4;
		final String section = "main";

		when(this.deckRepository.existsById(deckId)).thenReturn(true);
		when(this.cardRepository.existsById(cardId)).thenReturn(true);
		when(this.cardInDeckRepository.findByDeckIdAndCardIdAndSectionAndFinish(deckId, cardId, section, "nonfoil"))
				.thenReturn(Optional.empty());
		when(this.cardInDeckRepository.save(any(CardInDeckEntity.class))).thenReturn(this.testCardInDeck);
		when(this.deckRepository.findById(deckId)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);

		// When
		final Deck result = this.deckService.addCard(deckId, cardId, quantity, section, null);

		// Then
		assertThat(result).isNotNull();
		assertThat(result.getId()).isEqualTo(deckId);
		verify(this.deckRepository).existsById(deckId);
		verify(this.cardInDeckRepository).findByDeckIdAndCardIdAndSectionAndFinish(deckId, cardId, section, "nonfoil");
		verify(this.cardInDeckRepository).save(any(CardInDeckEntity.class));
	}

	@Test
	@DisplayName("Should increment quantity when adding existing card")
	void shouldIncrementQuantity_WhenAddingExistingCard() {
		// Given
		final Long deckId = 1L;
		final Long cardId = 100L;
		final int addQuantity = 2;
		final String section = "main";

		final CardInDeckEntity existingCard = CardInDeckEntity.builder().id(1L).deckId(deckId).cardId(cardId)
				.quantity(2).section(section).build();

		when(this.deckRepository.existsById(deckId)).thenReturn(true);
		when(this.cardRepository.existsById(cardId)).thenReturn(true);
		when(this.cardInDeckRepository.findByDeckIdAndCardIdAndSectionAndFinish(deckId, cardId, section, "nonfoil"))
				.thenReturn(Optional.of(existingCard));
		when(this.cardInDeckRepository.save(any(CardInDeckEntity.class))).thenReturn(existingCard);
		when(this.deckRepository.findById(deckId)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);

		// When
		final Deck result = this.deckService.addCard(deckId, cardId, addQuantity, section, null);

		// Then
		assertThat(result).isNotNull();
		assertThat(existingCard.getQuantity()).isEqualTo(4); // 2 + 2
		verify(this.cardInDeckRepository).save(existingCard);
	}

	@Test
	@DisplayName("Should add card to different sections independently")
	void shouldAddCardToDifferentSections() {
		// Given
		final Long deckId = 1L;
		final Long cardId = 100L;

		when(this.deckRepository.existsById(deckId)).thenReturn(true);
		when(this.cardRepository.existsById(cardId)).thenReturn(true);
		when(this.deckRepository.findById(deckId)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);

		// Main section
		when(this.cardInDeckRepository.findByDeckIdAndCardIdAndSectionAndFinish(deckId, cardId, "main", "nonfoil"))
				.thenReturn(Optional.empty());
		when(this.cardInDeckRepository.save(any(CardInDeckEntity.class))).thenReturn(this.testCardInDeck);

		// Sideboard section
		when(this.cardInDeckRepository.findByDeckIdAndCardIdAndSectionAndFinish(deckId, cardId, "sideboard", "nonfoil"))
				.thenReturn(Optional.empty());

		// When
		final Deck result1 = this.deckService.addCard(deckId, cardId, 4, "main", null);
		final Deck result2 = this.deckService.addCard(deckId, cardId, 2, "sideboard", null);

		// Then
		assertThat(result1).isNotNull();
		assertThat(result2).isNotNull();
		verify(this.cardInDeckRepository).findByDeckIdAndCardIdAndSectionAndFinish(deckId, cardId, "main", "nonfoil");
		verify(this.cardInDeckRepository).findByDeckIdAndCardIdAndSectionAndFinish(deckId, cardId, "sideboard", "nonfoil");
		verify(this.cardInDeckRepository, times(2)).save(any(CardInDeckEntity.class));
	}

	@Test
	@DisplayName("Should throw exception when adding card to non-existent deck")
	void shouldThrowException_WhenAddingCardToNonExistentDeck() {
		// Given
		when(this.deckRepository.existsById(999L)).thenReturn(false);

		// When/Then
		assertThatThrownBy(() -> this.deckService.addCard(999L, 100L, 4, "main", null))
				.isInstanceOf(DeckNotFoundException.class).hasMessageContaining("Deck not found with id: 999");

		verify(this.deckRepository).existsById(999L);
		verify(this.cardInDeckRepository, never()).save(any());
	}

	@Test
	@DisplayName("Should throw exception when adding card with invalid quantity")
	void shouldThrowException_WhenAddingCardWithInvalidQuantity() {
		// Given
		when(this.deckRepository.existsById(1L)).thenReturn(true);

		// When/Then - Zero quantity
		assertThatThrownBy(() -> this.deckService.addCard(1L, 100L, 0, "main", null))
				.isInstanceOf(InvalidDeckCompositionException.class)
				.hasMessageContaining("Quantity must be greater than 0");

		// When/Then - Negative quantity
		assertThatThrownBy(() -> this.deckService.addCard(1L, 100L, -5, "main", null))
				.isInstanceOf(InvalidDeckCompositionException.class)
				.hasMessageContaining("Quantity must be greater than 0");

		verify(this.cardInDeckRepository, never()).save(any());
	}

	@Test
	@DisplayName("Should reject adding more copies than the per-row limit")
	void shouldRejectQuantityAboveLimit() {
		// Given
		when(this.deckRepository.existsById(1L)).thenReturn(true);

		// When / Then
		assertThatThrownBy(() -> this.deckService.addCard(1L, 100L, 10_000, "main", null))
				.isInstanceOf(InvalidDeckCompositionException.class)
				.hasMessageContaining("at most 9999");

		verify(this.cardInDeckRepository, never()).save(any());
	}

	@Test
	@DisplayName("Should reject a merge that exceeds the per-row limit")
	void shouldRejectMergedQuantityAboveLimit() {
		// Given
		when(this.deckRepository.existsById(1L)).thenReturn(true);
		when(this.cardRepository.existsById(100L)).thenReturn(true);
		final CardInDeckEntity existing = CardInDeckEntity.builder().id(5L).deckId(1L).cardId(100L)
				.quantity(9999).section("main").build();
		when(this.cardInDeckRepository.findByDeckIdAndCardIdAndSectionAndFinish(1L, 100L, "main", "nonfoil"))
				.thenReturn(Optional.of(existing));

		// When / Then
		assertThatThrownBy(() -> this.deckService.addCard(1L, 100L, 1, "main", null))
				.isInstanceOf(InvalidDeckCompositionException.class)
				.hasMessageContaining("at most 9999");

		verify(this.cardInDeckRepository, never()).save(any());
	}

	@Test
	@DisplayName("Should throw exception when adding card with invalid section")
	void shouldThrowException_WhenAddingCardWithInvalidSection() {
		// Given
		when(this.deckRepository.existsById(1L)).thenReturn(true);

		// When/Then - Invalid section
		assertThatThrownBy(() -> this.deckService.addCard(1L, 100L, 4, "invalid", null))
				.isInstanceOf(InvalidDeckCompositionException.class).hasMessageContaining("Invalid section");

		// When/Then - Null section
		assertThatThrownBy(() -> this.deckService.addCard(1L, 100L, 4, null, null))
				.isInstanceOf(InvalidDeckCompositionException.class).hasMessageContaining("Invalid section");

		verify(this.cardInDeckRepository, never()).save(any());
	}

	@Test
	@DisplayName("Should accept all valid sections: main, sideboard, maybeboard")
	void shouldAcceptAllValidSections() {
		// Given
		final Long deckId = 1L;
		final Long cardId = 100L;

		when(this.deckRepository.existsById(deckId)).thenReturn(true);
		when(this.cardRepository.existsById(cardId)).thenReturn(true);
		when(this.deckRepository.findById(deckId)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);
		when(this.cardInDeckRepository.findByDeckIdAndCardIdAndSectionAndFinish(eq(deckId), eq(cardId), anyString(), anyString()))
				.thenReturn(Optional.empty());
		when(this.cardInDeckRepository.save(any(CardInDeckEntity.class))).thenReturn(this.testCardInDeck);

		// When/Then - All valid sections should work
		assertThat(this.deckService.addCard(deckId, cardId, 4, "main", null)).isNotNull();
		assertThat(this.deckService.addCard(deckId, cardId, 2, "sideboard", null)).isNotNull();
		assertThat(this.deckService.addCard(deckId, cardId, 1, "maybeboard", null)).isNotNull();

		verify(this.cardInDeckRepository, times(3)).save(any(CardInDeckEntity.class));
	}

	// ==================== REMOVE CARD TESTS ====================

	@Test
	@DisplayName("Should decrease quantity when removing card")
	void shouldDecreaseQuantity_WhenRemovingCard() {
		// Given
		final Long deckId = 1L;
		final Long cardId = 100L;
		final int removeQuantity = 1;
		final String section = "main";

		final CardInDeckEntity existingCard = CardInDeckEntity.builder().id(1L).deckId(deckId).cardId(cardId)
				.quantity(4).section(section).build();

		when(this.deckRepository.existsById(deckId)).thenReturn(true);
		when(this.cardInDeckRepository.findByDeckIdAndCardIdAndSectionAndFinish(deckId, cardId, section, "nonfoil"))
				.thenReturn(Optional.of(existingCard));
		when(this.cardInDeckRepository.save(any(CardInDeckEntity.class))).thenReturn(existingCard);
		when(this.deckRepository.findById(deckId)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);

		// When
		final Deck result = this.deckService.removeCard(deckId, cardId, removeQuantity, section, null);

		// Then
		assertThat(result).isNotNull();
		assertThat(existingCard.getQuantity()).isEqualTo(3); // 4 - 1
		verify(this.cardInDeckRepository).save(existingCard);
		verify(this.cardInDeckRepository, never()).deleteByDeckIdAndCardIdAndSectionAndFinish(any(), any(), any(), any());
	}

	@Test
	@DisplayName("Should delete card when quantity reaches zero")
	void shouldDeleteCard_WhenQuantityReachesZero() {
		// Given
		final Long deckId = 1L;
		final Long cardId = 100L;
		final int removeQuantity = 4;
		final String section = "main";

		final CardInDeckEntity existingCard = CardInDeckEntity.builder().id(1L).deckId(deckId).cardId(cardId)
				.quantity(4).section(section).build();

		when(this.deckRepository.existsById(deckId)).thenReturn(true);
		when(this.cardInDeckRepository.findByDeckIdAndCardIdAndSectionAndFinish(deckId, cardId, section, "nonfoil"))
				.thenReturn(Optional.of(existingCard));
		doNothing().when(this.cardInDeckRepository).deleteByDeckIdAndCardIdAndSectionAndFinish(deckId, cardId, section, "nonfoil");
		when(this.deckRepository.findById(deckId)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);

		// When
		final Deck result = this.deckService.removeCard(deckId, cardId, removeQuantity, section, null);

		// Then
		assertThat(result).isNotNull();
		verify(this.cardInDeckRepository).deleteByDeckIdAndCardIdAndSectionAndFinish(deckId, cardId, section, "nonfoil");
		verify(this.cardInDeckRepository, never()).save(any());
	}

	@Test
	@DisplayName("Should delete card when removing more than available quantity")
	void shouldDeleteCard_WhenRemovingMoreThanAvailable() {
		// Given
		final Long deckId = 1L;
		final Long cardId = 100L;
		final int removeQuantity = 10;
		final String section = "main";

		final CardInDeckEntity existingCard = CardInDeckEntity.builder().id(1L).deckId(deckId).cardId(cardId)
				.quantity(4).section(section).build();

		when(this.deckRepository.existsById(deckId)).thenReturn(true);
		when(this.cardInDeckRepository.findByDeckIdAndCardIdAndSectionAndFinish(deckId, cardId, section, "nonfoil"))
				.thenReturn(Optional.of(existingCard));
		doNothing().when(this.cardInDeckRepository).deleteByDeckIdAndCardIdAndSectionAndFinish(deckId, cardId, section, "nonfoil");
		when(this.deckRepository.findById(deckId)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);

		// When
		final Deck result = this.deckService.removeCard(deckId, cardId, removeQuantity, section, null);

		// Then
		assertThat(result).isNotNull();
		verify(this.cardInDeckRepository).deleteByDeckIdAndCardIdAndSectionAndFinish(deckId, cardId, section, "nonfoil");
	}

	@Test
	@DisplayName("Should throw exception when removing card from non-existent deck")
	void shouldThrowException_WhenRemovingCardFromNonExistentDeck() {
		// Given
		when(this.deckRepository.existsById(999L)).thenReturn(false);

		// When/Then
		assertThatThrownBy(() -> this.deckService.removeCard(999L, 100L, 1, "main", null))
				.isInstanceOf(DeckNotFoundException.class).hasMessageContaining("Deck not found with id: 999");

		verify(this.deckRepository).existsById(999L);
		verify(this.cardInDeckRepository, never()).deleteByDeckIdAndCardIdAndSectionAndFinish(any(), any(), any(), any());
	}

	@Test
	@DisplayName("Should throw exception when removing non-existent card from deck")
	void shouldThrowException_WhenRemovingNonExistentCard() {
		// Given
		final Long deckId = 1L;
		final Long cardId = 999L;
		final String section = "main";

		when(this.deckRepository.existsById(deckId)).thenReturn(true);
		when(this.cardInDeckRepository.findByDeckIdAndCardIdAndSectionAndFinish(deckId, cardId, section, "nonfoil"))
				.thenReturn(Optional.empty());

		// When/Then
		assertThatThrownBy(() -> this.deckService.removeCard(deckId, cardId, 1, section, null))
				.isInstanceOf(InvalidDeckCompositionException.class)
				.hasMessageContaining("Card not found in deck section");

		verify(this.cardInDeckRepository, never()).deleteByDeckIdAndCardIdAndSectionAndFinish(any(), any(), any(), any());
	}

	@Test
	@DisplayName("Should throw exception when removing card with invalid quantity")
	void shouldThrowException_WhenRemovingCardWithInvalidQuantity() {
		// Given
		when(this.deckRepository.existsById(1L)).thenReturn(true);

		// When/Then - Zero quantity
		assertThatThrownBy(() -> this.deckService.removeCard(1L, 100L, 0, "main", null))
				.isInstanceOf(InvalidDeckCompositionException.class)
				.hasMessageContaining("Quantity must be greater than 0");

		// When/Then - Negative quantity
		assertThatThrownBy(() -> this.deckService.removeCard(1L, 100L, -5, "main", null))
				.isInstanceOf(InvalidDeckCompositionException.class)
				.hasMessageContaining("Quantity must be greater than 0");

		verify(this.cardInDeckRepository, never()).deleteByDeckIdAndCardIdAndSectionAndFinish(any(), any(), any(), any());
	}

	@Test
	@DisplayName("Should throw exception when removing card with invalid section")
	void shouldThrowException_WhenRemovingCardWithInvalidSection() {
		// Given
		when(this.deckRepository.existsById(1L)).thenReturn(true);

		// When/Then
		assertThatThrownBy(() -> this.deckService.removeCard(1L, 100L, 1, "invalid", null))
				.isInstanceOf(InvalidDeckCompositionException.class).hasMessageContaining("Invalid section");

		verify(this.cardInDeckRepository, never()).deleteByDeckIdAndCardIdAndSectionAndFinish(any(), any(), any(), any());
	}

	@Test
	@DisplayName("Should remove card from specific section only")
	void shouldRemoveCardFromSpecificSectionOnly() {
		// Given
		final Long deckId = 1L;
		final Long cardId = 100L;

		final CardInDeckEntity mainCard = CardInDeckEntity.builder().id(1L).deckId(deckId).cardId(cardId).quantity(4)
				.section("main").build();

		when(this.deckRepository.existsById(deckId)).thenReturn(true);
		when(this.cardInDeckRepository.findByDeckIdAndCardIdAndSectionAndFinish(deckId, cardId, "main", "nonfoil"))
				.thenReturn(Optional.of(mainCard));
		doNothing().when(this.cardInDeckRepository).deleteByDeckIdAndCardIdAndSectionAndFinish(deckId, cardId, "main", "nonfoil");
		when(this.deckRepository.findById(deckId)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);

		// When
		this.deckService.removeCard(deckId, cardId, 4, "main", null);

		// Then - Should only delete from main, not from sideboard
		verify(this.cardInDeckRepository).deleteByDeckIdAndCardIdAndSectionAndFinish(deckId, cardId, "main", "nonfoil");
		verify(this.cardInDeckRepository, never()).deleteByDeckIdAndCardIdAndSectionAndFinish(deckId, cardId, "sideboard", "nonfoil");
	}

	@Test
	@DisplayName("Should remove the commander row when the last copy disappears")
	void shouldRemoveCommander_WhenLastCopyDeleted() {
		// Given
		final CardInDeckEntity existingCard = CardInDeckEntity.builder().id(1L).deckId(1L).cardId(100L)
				.quantity(1).section("main").build();
		when(this.deckRepository.existsById(1L)).thenReturn(true);
		when(this.cardInDeckRepository.findByDeckIdAndCardIdAndSectionAndFinish(1L, 100L, "main", "nonfoil"))
				.thenReturn(Optional.of(existingCard));
		when(this.cardInDeckRepository.existsByDeckIdAndCardId(1L, 100L)).thenReturn(false);
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);

		// When
		this.deckService.removeCard(1L, 100L, 1, "main", null);

		// Then
		verify(this.cardInDeckRepository).deleteByDeckIdAndCardIdAndSectionAndFinish(1L, 100L, "main", "nonfoil");
		verify(this.deckCommanderRepository).deleteByDeckIdAndCardId(1L, 100L);
	}

	@Test
	@DisplayName("Should keep the commander row when copies remain in another section")
	void shouldKeepCommander_WhenCopiesRemainInAnotherSection() {
		// Given
		final CardInDeckEntity existingCard = CardInDeckEntity.builder().id(1L).deckId(1L).cardId(100L)
				.quantity(1).section("main").build();
		when(this.deckRepository.existsById(1L)).thenReturn(true);
		when(this.cardInDeckRepository.findByDeckIdAndCardIdAndSectionAndFinish(1L, 100L, "main", "nonfoil"))
				.thenReturn(Optional.of(existingCard));
		when(this.cardInDeckRepository.existsByDeckIdAndCardId(1L, 100L)).thenReturn(true);
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);

		// When
		this.deckService.removeCard(1L, 100L, 1, "main", null);

		// Then
		verify(this.cardInDeckRepository).deleteByDeckIdAndCardIdAndSectionAndFinish(1L, 100L, "main", "nonfoil");
		verify(this.deckCommanderRepository, never()).deleteByDeckIdAndCardId(anyLong(), anyLong());
	}

	@Test
	@DisplayName("Should keep the commander row on a partial removal")
	void shouldKeepCommander_WhenRemovalIsPartial() {
		// Given
		final CardInDeckEntity existingCard = CardInDeckEntity.builder().id(1L).deckId(1L).cardId(100L)
				.quantity(4).section("main").build();
		when(this.deckRepository.existsById(1L)).thenReturn(true);
		when(this.cardInDeckRepository.findByDeckIdAndCardIdAndSectionAndFinish(1L, 100L, "main", "nonfoil"))
				.thenReturn(Optional.of(existingCard));
		when(this.cardInDeckRepository.save(any(CardInDeckEntity.class))).thenReturn(existingCard);
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);

		// When
		this.deckService.removeCard(1L, 100L, 1, "main", null);

		// Then
		verify(this.cardInDeckRepository, never()).deleteByDeckIdAndCardIdAndSectionAndFinish(anyLong(), anyLong(), anyString(), anyString());
		verify(this.deckCommanderRepository, never()).deleteByDeckIdAndCardId(anyLong(), anyLong());
	}

	// ==================== DRAFT STATUS AND MODIFICATION TIME ====================

	@Test
	@DisplayName("Should force draft status when creating a deck")
	void shouldForceDraftStatus_WhenCreatingDeck() {
		// Given
		final Deck newDeck = this.testDeck.toBuilder().id(null).created(null).modified(null).build();
		this.testDeckEntity.setStatus(DeckStatus.PUBLISHED.getValue());
		this.testDeckEntity.setPublishedAt(LocalDateTime.now());

		when(this.deckEntityMapper.toEntity(any(Deck.class))).thenReturn(this.testDeckEntity);
		when(this.deckRepository.save(any(DeckEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);

		// When
		this.deckService.create(newDeck);

		// Then
		final ArgumentCaptor<DeckEntity> captor = ArgumentCaptor.forClass(DeckEntity.class);
		verify(this.deckRepository).save(captor.capture());
		assertThat(captor.getValue().getStatus()).isEqualTo(DeckStatus.DRAFT.getValue());
		assertThat(captor.getValue().getPublishedAt()).isNull();
	}

	@Test
	@DisplayName("Should refuse to update a published deck")
	void shouldReturnDeckToDraft_WhenUpdating() {
		// Given
		this.testDeckEntity.setStatus(DeckStatus.PUBLISHED.getValue());
		this.testDeckEntity.setPublishedAt(LocalDateTime.now());
		final Deck updatedDeck = this.testDeck.toBuilder().name("Updated Deck").build();

		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(this.testDeckEntity));

		// When/Then
		assertThatThrownBy(() -> this.deckService.update(1L, updatedDeck))
				.isInstanceOf(InvalidDeckCompositionException.class)
				.hasMessageContaining("read-only");
		verify(this.deckRepository, never()).save(any());
	}

	@Test
	@DisplayName("Should update the deck modification time when adding a card")
	void shouldUpdateModificationTime_WhenAddingCard() {
		// Given
		final LocalDateTime before = LocalDateTime.of(2020, 1, 1, 0, 0);
		this.testDeckEntity.setModified(before);

		when(this.deckRepository.existsById(1L)).thenReturn(true);
		when(this.cardRepository.existsById(100L)).thenReturn(true);
		when(this.cardInDeckRepository.findByDeckIdAndCardIdAndSectionAndFinish(1L, 100L, "main", "nonfoil"))
				.thenReturn(Optional.empty());
		when(this.cardInDeckRepository.save(any(CardInDeckEntity.class))).thenReturn(this.testCardInDeck);
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);

		// When
		this.deckService.addCard(1L, 100L, 4, "main", null);

		// Then - the managed deck is mutated and dirty checking persists it
		assertThat(this.testDeckEntity.getModified()).isAfter(before);
		assertThat(this.testDeckEntity.getStatus()).isEqualTo(DeckStatus.DRAFT.getValue());
		assertThat(this.testDeckEntity.getPublishedAt()).isNull();
	}

	@Test
	@DisplayName("Should refuse to add cards to a published deck")
	void shouldRefuseAddingCardsToPublishedDeck() {
		// Given
		when(this.deckRepository.existsById(1L)).thenReturn(true);
		when(this.deckRepository.findStatusById(1L)).thenReturn(Optional.of(DeckStatus.PUBLISHED.getValue()));

		// When/Then
		assertThatThrownBy(() -> this.deckService.addCard(1L, 100L, 4, "main", null))
				.isInstanceOf(InvalidDeckCompositionException.class)
				.hasMessageContaining("read-only");
		verify(this.cardInDeckRepository, never()).save(any());
	}

	@Test
	@DisplayName("Should reject adding a non-existent card")
	void shouldThrowException_WhenAddingNonExistentCard() {
		// Given
		when(this.deckRepository.existsById(1L)).thenReturn(true);
		when(this.cardRepository.existsById(100L)).thenReturn(false);

		// When/Then
		assertThatThrownBy(() -> this.deckService.addCard(1L, 100L, 4, "main", null))
				.isInstanceOf(CardNotFoundException.class)
				.hasMessageContaining("Card not found with id: 100");

		verify(this.cardInDeckRepository, never()).save(any());
	}

	@Test
	@DisplayName("Should update the deck modification time when removing a card")
	void shouldUpdateModificationTime_WhenRemovingCard() {
		// Given
		final LocalDateTime before = LocalDateTime.of(2020, 1, 1, 0, 0);
		this.testDeckEntity.setModified(before);
		final CardInDeckEntity existingCard = CardInDeckEntity.builder().id(1L).deckId(1L).cardId(100L)
				.quantity(4).section("main").build();

		when(this.deckRepository.existsById(1L)).thenReturn(true);
		when(this.cardInDeckRepository.findByDeckIdAndCardIdAndSectionAndFinish(1L, 100L, "main", "nonfoil"))
				.thenReturn(Optional.of(existingCard));
		doNothing().when(this.cardInDeckRepository).deleteByDeckIdAndCardIdAndSectionAndFinish(1L, 100L, "main", "nonfoil");
		when(this.cardInDeckRepository.existsByDeckIdAndCardId(1L, 100L)).thenReturn(false);
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);

		// When
		this.deckService.removeCard(1L, 100L, 4, "main", null);

		// Then - the managed deck is mutated and dirty checking persists it
		assertThat(this.testDeckEntity.getModified()).isAfter(before);
		assertThat(this.testDeckEntity.getStatus()).isEqualTo(DeckStatus.DRAFT.getValue());
		assertThat(this.testDeckEntity.getPublishedAt()).isNull();
	}

	private static DeckValidationResult validationResult(DeckIssue... issues) {
		final boolean hasError = Arrays.stream(issues).anyMatch(issue -> issue.getSeverity() == IssueSeverity.ERROR);
		return DeckValidationResult.builder()
				.deckId(1L)
				.status(DeckStatus.DRAFT)
				.validationStatus(hasError ? ValidationStatus.ILLEGAL : ValidationStatus.LEGAL)
				.issues(List.of(issues))
				.build();
	}

	@Test
	@DisplayName("Should pass an anonymous viewer to the visibility filter")
	void shouldQueryVisibilityForAnonymous() {
		// Given
		when(this.deckRepository.searchVisible(isNull(), isNull(), isNull(), isNull(), eq(false),
				any(Pageable.class))).thenReturn(Page.empty());

		// When
		final List<Deck> result = this.deckService.getAll(10, 0, null, null, null, null);

		// Then
		assertThat(result).isEmpty();
		verify(this.deckRepository).searchVisible(null, null, null, null, false, Pageable.ofSize(10));
	}

	@Test
	@DisplayName("Should pass a signed-in viewer to the visibility filter")
	void shouldQueryVisibilityForAuthenticatedViewer() {
		// Given
		final Actor viewer = new Actor(4L, "janedoe", false);
		when(this.deckRepository.searchVisible(eq(4L), isNull(), eq("draft"), eq(4L), eq(false),
				any(Pageable.class))).thenReturn(Page.empty());

		// When
		final List<Deck> result = this.deckService.getAll(10, 0, 4L, null, DeckStatus.DRAFT, viewer);

		// Then
		assertThat(result).isEmpty();
		verify(this.deckRepository).searchVisible(4L, null, "draft", 4L, false, Pageable.ofSize(10));
	}

	@Test
	@DisplayName("Should return paged decks with the card summary")
	void shouldReturnPagedDecksWithCardSummary() {
		// Given
		final UUID oracleId = UUID.randomUUID();
		final CardEntity card = new CardEntity();
		card.setId(100L);
		card.setName("Lightning Bolt");
		card.setManaCost("{R}");
		card.setCmc(1);
		card.setTypeLine("Instant");
		card.setCardType("Instant");
		card.setRarity("common");
		card.setImageUrl("https://example.com/bolt.jpg");
		card.setLayout("split");
		card.setCardSetId(7L);
		card.setCollectorNumber("001");
		card.setCopiesLimit(4);
		card.setOracleId(oracleId);

		final SetEntity set = new SetEntity();
		set.setId(7L);
		set.setName("Dominaria United");
		set.setCode("DMU");

		final Page<DeckEntity> page = new PageImpl<>(List.of(this.testDeckEntity),
				org.springframework.data.domain.PageRequest.of(0, 10), 25);
		when(this.deckRepository.searchVisible(isNull(), isNull(), isNull(), eq(1L), eq(true),
				any(Pageable.class))).thenReturn(page);
		when(this.cardInDeckRepository.findByDeckIdIn(anyCollection())).thenReturn(List.of(this.testCardInDeck));
		when(this.cardRepository.findAllById(Set.of(100L))).thenReturn(List.of(card));
		when(this.setRepository.findAllById(Set.of(7L))).thenReturn(List.of(set));
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);
		when(this.deckCommanderRepository.findByDeckIdIn(anyCollection())).thenReturn(List.of());

		// When
		final DeckListResult result = this.deckService.getAllPage(10, 0, null, null, null, ADMIN);

		// Then
		assertThat(result.getTotalCount()).isEqualTo(25);
		final Deck.CardInDeck cardInDeck = result.getDecks().getFirst().getCards().getFirst();
		assertThat(cardInDeck.getCardName()).isEqualTo("Lightning Bolt");
		assertThat(cardInDeck.getManaCost()).isEqualTo("{R}");
		assertThat(cardInDeck.getCmc()).isEqualTo(1);
		assertThat(cardInDeck.getTypeLine()).isEqualTo("Instant");
		assertThat(cardInDeck.getCardType()).isEqualTo("Instant");
		assertThat(cardInDeck.getRarity()).isEqualTo("common");
		assertThat(cardInDeck.getImageUrl()).isEqualTo("https://example.com/bolt.jpg");
		assertThat(cardInDeck.getLayout()).isEqualTo("split");
		assertThat(cardInDeck.getCardSetCode()).isEqualTo("DMU");
		assertThat(cardInDeck.getCollectorNumber()).isEqualTo("001");
		assertThat(cardInDeck.getCopiesLimit()).isEqualTo(4);
		assertThat(cardInDeck.getOracleId()).isEqualTo(oracleId);
	}

	@Test
	@DisplayName("Should return the total count for the user deck page")
	void shouldReturnUserDeckPage() {
		// Given
		final Page<DeckEntity> page = new PageImpl<>(List.of(this.testDeckEntity),
				org.springframework.data.domain.PageRequest.of(0, 1), 3);
		when(this.deckRepository.findByUserId(1L, Pageable.ofSize(1))).thenReturn(page);
		when(this.cardInDeckRepository.findByDeckIdIn(anyCollection())).thenReturn(List.of());
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);
		when(this.deckCommanderRepository.findByDeckIdIn(anyCollection())).thenReturn(List.of());

		// When
		final DeckListResult result = this.deckService.findByUserIdPage(1L, 1, 0);

		// Then
		assertThat(result.getTotalCount()).isEqualTo(3);
		assertThat(result.getDecks()).hasSize(1);
		verify(this.deckRepository).findByUserId(1L, Pageable.ofSize(1));
	}
}
