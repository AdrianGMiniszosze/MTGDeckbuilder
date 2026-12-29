package com.deckbuilder.mtgdeckbuilder.application;

import com.deckbuilder.mtgdeckbuilder.application.implement.DeckServiceImpl;
import com.deckbuilder.mtgdeckbuilder.application.implement.DeckAccessPolicy;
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
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.DuplicateCardException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.FormatNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidDeckCompositionException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidQueryParameterException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.StaleDeckVersionException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.mapper.DeckEntityMapper;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardInDeckEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckCommanderEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.SetEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.CurrentActorProvider;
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
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;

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

	@Mock
	private CurrentActorProvider currentActorProvider;

	@Spy
	private DeckAccessPolicy deckAccessPolicy;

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
		this.testDeckEntity.setStatus(DeckStatus.DRAFT.getValue());
		this.testDeckEntity.setCreated(LocalDateTime.now());
		this.testDeckEntity.setModified(LocalDateTime.now());
		lenient().when(this.deckRepository.findById(anyLong())).thenAnswer(invocation ->
				invocation.<Long>getArgument(0).equals(1L) ? Optional.of(this.testDeckEntity) : Optional.empty());
		lenient().when(this.deckRepository.findByIdForUpdate(anyLong())).thenAnswer(invocation ->
				this.deckRepository.findById(invocation.getArgument(0)));
		lenient().when(this.currentActorProvider.requireActor()).thenReturn(ADMIN);
		lenient().when(this.currentActorProvider.currentActorOrNull()).thenReturn(ADMIN);
		lenient().when(this.deckEntityMapper.toModel(any(DeckEntity.class))).thenReturn(this.testDeck);
		lenient().doNothing().when(this.deckAccessPolicy).requireRead(any(Deck.class), any());
		lenient().doNothing().when(this.deckAccessPolicy).requireWrite(any(Deck.class), any());
		lenient().doNothing().when(this.deckAccessPolicy).requireSelfOrAdmin(any(), any());
		lenient().doNothing().when(this.deckAccessPolicy).requireAdmin(any());

		this.testCardInDeck = CardInDeckEntity.builder().id(1L).deckId(1L).cardId(100L).quantity(2).section("main")
				.build();
	}

	@Test
	@DisplayName("Should hide another user's draft when read directly through the service")
	void shouldHideForeignDraftFromServiceRead() {
		final DeckEntity hiddenDraft = new DeckEntity();
		hiddenDraft.setId(2L);
		hiddenDraft.setUserId(2L);
		hiddenDraft.setStatus("draft");
		hiddenDraft.setIsPrivate(true);
		when(this.deckRepository.findById(2L)).thenReturn(Optional.of(hiddenDraft));
		when(this.deckEntityMapper.toModel(hiddenDraft)).thenReturn(Deck.builder().id(2L).userId(2L)
				.status(DeckStatus.DRAFT).isPrivate(true).build());
		when(this.currentActorProvider.currentActorOrNull()).thenReturn(new Actor(3L, "stranger", false));
		doCallRealMethod().when(this.deckAccessPolicy).requireRead(any(Deck.class), any());

		assertThatThrownBy(() -> this.deckService.findById(2L))
				.isInstanceOf(DeckNotFoundException.class);
		verify(this.cardInDeckRepository, never()).findByDeckId(2L);
	}

	@Test
	@DisplayName("Should filter decks by public, owner, admin, and anonymous visibility")
	void shouldFilterDecksByViewerVisibility() {
		final List<DeckEntity> decks = List.of(
				deckEntity(11L, 1L, DeckStatus.PUBLISHED, false),
				deckEntity(12L, 5L, DeckStatus.DRAFT, true),
				deckEntity(13L, 8L, DeckStatus.DRAFT, true),
				deckEntity(14L, 8L, DeckStatus.PUBLISHED, true));
		when(this.deckRepository.findByFormatId(1L)).thenReturn(decks);
		when(this.cardInDeckRepository.findByDeckIdIn(any())).thenReturn(List.of());
		when(this.deckCommanderRepository.findByDeckIdIn(any())).thenReturn(List.of());
		when(this.deckEntityMapper.toModel(any(DeckEntity.class))).thenAnswer(invocation -> {
			final DeckEntity entity = invocation.getArgument(0);
			return Deck.builder().id(entity.getId()).build();
		});

		when(this.currentActorProvider.currentActorOrNull()).thenReturn(new Actor(5L, "owner", false));
		assertThat(this.deckService.findByFormat(1L)).extracting(Deck::getId).containsExactly(11L, 12L);

		when(this.currentActorProvider.currentActorOrNull()).thenReturn(ADMIN);
		assertThat(this.deckService.findByFormat(1L)).extracting(Deck::getId)
				.containsExactly(11L, 12L, 13L, 14L);

		when(this.currentActorProvider.currentActorOrNull()).thenReturn(null);
		assertThat(this.deckService.findByFormat(1L)).extracting(Deck::getId).containsExactly(11L);
	}

	@Test
	@DisplayName("Should allow capability-backed reads of a private deck")
	void shouldAllowPrivateDeckReadThroughShareCapability() {
		final DeckEntity privateDeck = new DeckEntity();
		privateDeck.setId(7L);
		privateDeck.setUserId(2L);
		privateDeck.setStatus("draft");
		privateDeck.setIsPrivate(true);
		when(this.deckRepository.findById(7L)).thenReturn(Optional.of(privateDeck));
		when(this.cardInDeckRepository.findByDeckId(7L)).thenReturn(List.of());
		when(this.deckCommanderRepository.findByDeckId(7L)).thenReturn(List.of());
		assertThat(this.deckService.findSharedWithValidation(7L)).isPresent();
		verify(this.deckAccessPolicy, never()).requireRead(any(Deck.class), any());
	}

	@Test
	@DisplayName("Should forbid a foreign write to a public deck before mutating it")
	void shouldForbidForeignPublicDeckWriteAtServiceLayer() {
		this.testDeckEntity.setStatus("published");
		when(this.deckRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck.toBuilder()
				.status(DeckStatus.PUBLISHED).isPrivate(false).build());
		when(this.currentActorProvider.currentActorOrNull()).thenReturn(new Actor(2L, "stranger", false));
		doCallRealMethod().when(this.deckAccessPolicy).requireWrite(any(Deck.class), any());

		assertThatThrownBy(() -> this.deckService.updateWithValidation(1L, Deck.builder().name("changed").build()))
				.isInstanceOf(com.deckbuilder.mtgdeckbuilder.infrastructure.exception.ForbiddenOperationException.class);
		verify(this.deckRepository, never()).save(any(DeckEntity.class));
	}

	@Test
	@DisplayName("Should forbid deleting a foreign public deck through the service")
	void shouldForbidForeignPublicDeckDeleteAtServiceLayer() {
		this.testDeckEntity.setStatus("published");
		when(this.deckRepository.existsById(1L)).thenReturn(true);
		when(this.deckRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck.toBuilder()
				.status(DeckStatus.PUBLISHED).isPrivate(false).build());
		when(this.currentActorProvider.currentActorOrNull()).thenReturn(new Actor(2L, "stranger", false));
		doCallRealMethod().when(this.deckAccessPolicy).requireWrite(any(Deck.class), any());

		assertThatThrownBy(() -> this.deckService.deleteById(1L))
				.isInstanceOf(com.deckbuilder.mtgdeckbuilder.infrastructure.exception.ForbiddenOperationException.class);
		verify(this.deckRepository, never()).delete(any(DeckEntity.class));
		verify(this.deckRepository, never()).deleteById(1L);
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
	@DisplayName("Should expose validation on summaries outside pending when requested")
	void shouldExposeValidationOutsidePendingWhenRequested() {
		final Page<DeckEntity> page = new PageImpl<>(List.of(this.testDeckEntity), PageRequest.of(0, 10), 1);
		when(this.deckRepository.searchVisible(isNull(), isNull(), isNull(), eq(1L), eq(true),
				any(Pageable.class))).thenReturn(page);
		when(this.cardInDeckRepository.sumQuantitiesByDeckIds(anyCollection())).thenReturn(List.of());
		when(this.userRepository.findAllById(any())).thenReturn(List.of());
		final DeckValidationResult validation = validationResult(
				DeckIssue.builder().severity(IssueSeverity.ERROR).code(DeckIssueCode.DECK_TOO_SMALL)
					.message("small").build(),
				DeckIssue.builder().severity(IssueSeverity.WARNING).code(DeckIssueCode.LEGALITY_UNKNOWN)
					.message("unknown").build());
		when(this.deckValidationService.evaluateAll(List.of(this.testDeckEntity)))
			.thenReturn(Map.of(1L, validation));

		final DeckSummaryListResult result = this.deckService.getSummaryPage(10, 0, null, null, null, null, null,
				null, true, ADMIN);

		assertThat(result.getDecks()).singleElement().satisfies(summary -> {
			assertThat(summary.getErrorCount()).isEqualTo(1);
			assertThat(summary.getWarningCount()).isEqualTo(1);
			assertThat(summary.getValidationStatus()).isEqualTo(ValidationStatus.ILLEGAL);
		});
		verify(this.deckValidationService).evaluateAll(List.of(this.testDeckEntity));
	}

	@Test
	@DisplayName("Should filter and paginate validation results in one batch")
	void shouldFilterAndPaginateValidationResultsInBatch() {
		final DeckEntity second = summaryDeck(2L, "Second");
		final DeckEntity third = summaryDeck(3L, "Third");
		final Pageable batchPage = PageRequest.of(0, 100, Sort.by("id").ascending());
		when(this.deckRepository.searchVisible(isNull(), isNull(), isNull(), eq(1L), eq(true),
				eq(batchPage))).thenReturn(new PageImpl<>(List.of(this.testDeckEntity, second, third), batchPage, 3));
		when(this.cardInDeckRepository.sumQuantitiesByDeckIds(anyCollection())).thenReturn(List.of());
		when(this.userRepository.findAllById(any())).thenReturn(List.of());
		final DeckValidationResult legal = validationResult();
		final DeckValidationResult illegal = validationResult(DeckIssue.builder().severity(IssueSeverity.ERROR)
			.code(DeckIssueCode.DECK_TOO_SMALL).message("small").build());
		final DeckValidationResult unknown = DeckValidationResult.builder()
			.deckId(3L)
			.status(DeckStatus.DRAFT)
			.validationStatus(ValidationStatus.UNKNOWN)
			.issues(List.of(DeckIssue.builder().severity(IssueSeverity.WARNING)
				.code(DeckIssueCode.LEGALITY_UNKNOWN).message("unknown").build()))
			.build();
		when(this.deckValidationService.evaluateAll(List.of(this.testDeckEntity, second, third)))
			.thenReturn(Map.of(1L, legal, 2L, illegal, 3L, unknown));

		final DeckSummaryListResult firstPage = this.deckService.getSummaryPage(1, 0, null, null, null, null, true,
				null, false, ADMIN);
		final DeckSummaryListResult unknownOnly = this.deckService.getSummaryPage(10, 0, null, null, null, null, null,
				ValidationStatus.UNKNOWN, false, ADMIN);
		final DeckSummaryListResult outOfRange = this.deckService.getSummaryPage(1, 5, null, null, null, null, true,
				null, false, ADMIN);

		assertThat(firstPage.getTotalCount()).isEqualTo(2);
		assertThat(firstPage.getDecks()).singleElement().satisfies(summary -> {
			assertThat(summary.getId()).isEqualTo(2L);
			assertThat(summary.getErrorCount()).isEqualTo(1);
			assertThat(summary.getValidationStatus()).isEqualTo(ValidationStatus.ILLEGAL);
		});
		assertThat(unknownOnly.getTotalCount()).isEqualTo(1);
		assertThat(unknownOnly.getDecks()).singleElement()
			.satisfies(summary -> assertThat(summary.getValidationStatus()).isEqualTo(ValidationStatus.UNKNOWN));
		assertThat(outOfRange.getTotalCount()).isEqualTo(2);
		assertThat(outOfRange.getDecks()).isEmpty();
		verify(this.deckValidationService, times(3)).evaluateAll(List.of(this.testDeckEntity, second, third));
		verify(this.deckValidationService, never()).evaluate(anyLong());
		verify(this.deckRepository, times(3)).searchVisible(isNull(), isNull(), isNull(), eq(1L), eq(true),
				eq(batchPage));
	}

	@Test
	@DisplayName("Should validate filtered decks in bounded pages and keep the requested page")
	void shouldValidateFilteredDecksInBoundedPages() {
		final Pageable firstRequest = PageRequest.of(0, 100, Sort.by("id").ascending());
		final Pageable secondRequest = PageRequest.of(1, 100, Sort.by("id").ascending());
		final List<DeckEntity> firstBatch = IntStream.rangeClosed(1, 100)
			.mapToObj(id -> summaryDeck((long) id, "Deck " + id))
			.toList();
		final List<DeckEntity> lastBatch = List.of(summaryDeck(101L, "Deck 101"));
		when(this.deckRepository.searchVisible(isNull(), isNull(), isNull(), eq(1L), eq(true), eq(firstRequest)))
			.thenReturn(new PageImpl<>(firstBatch, firstRequest, 101));
		when(this.deckRepository.searchVisible(isNull(), isNull(), isNull(), eq(1L), eq(true), eq(secondRequest)))
			.thenReturn(new PageImpl<>(lastBatch, secondRequest, 101));
		when(this.deckValidationService.evaluateAll(anyList())).thenAnswer(invocation -> {
			final List<DeckEntity> batch = invocation.getArgument(0);
			final Map<Long, DeckValidationResult> results = new HashMap<>();
			for (final DeckEntity entity : batch) {
				final long id = entity.getId();
				results.put(id, validationForDeck(id, id % 2 == 1));
			}
			return results;
		});
		when(this.deckEntityMapper.toModel(any(DeckEntity.class))).thenAnswer(invocation -> {
			final DeckEntity entity = invocation.getArgument(0);
			return Deck.builder().id(entity.getId()).build();
		});
		when(this.cardInDeckRepository.findByDeckIdIn(anyCollection())).thenReturn(List.of());
		when(this.deckCommanderRepository.findByDeckIdIn(anyCollection())).thenReturn(List.of());

		final DeckListResult result = this.deckService.getAllPage(10, 2, null, null, null, null, true, null, ADMIN);

		assertThat(result.getTotalCount()).isEqualTo(51);
		assertThat(result.getDecks()).extracting(Deck::getId).containsExactly(41L, 43L, 45L, 47L, 49L, 51L, 53L, 55L,
				57L, 59L);
		verify(this.deckValidationService).evaluateAll(firstBatch);
		verify(this.deckValidationService).evaluateAll(lastBatch);
		verify(this.deckRepository).searchVisible(isNull(), isNull(), isNull(), eq(1L), eq(true), eq(firstRequest));
		verify(this.deckRepository).searchVisible(isNull(), isNull(), isNull(), eq(1L), eq(true), eq(secondRequest));
	}

	@Test
	@DisplayName("Should allow exactly the maximum visible decks in a validation filter and paginate")
	void shouldAllowExactValidationFilterLimit() {
		when(this.deckRepository.searchVisible(isNull(), isNull(), isNull(), eq(1L), eq(true), any(Pageable.class)))
			.thenAnswer(invocation -> {
				final Pageable requested = invocation.getArgument(5);
				final int first = requested.getPageNumber() * 100 + 1;
				final List<DeckEntity> content = IntStream.range(first, Math.min(first + 100, 1_001))
					.mapToObj(id -> summaryDeck((long) id, "Deck " + id))
					.toList();
				return new PageImpl<>(content, requested, 1_000);
			});
		when(this.deckValidationService.evaluateAll(anyList())).thenAnswer(invocation -> {
			final List<DeckEntity> batch = invocation.getArgument(0);
			final Map<Long, DeckValidationResult> results = new HashMap<>();
			for (final DeckEntity entity : batch) {
				results.put(entity.getId(), validationForDeck(entity.getId(), true));
			}
			return results;
		});
		when(this.deckEntityMapper.toModel(any(DeckEntity.class))).thenAnswer(invocation -> {
			final DeckEntity entity = invocation.getArgument(0);
			return Deck.builder().id(entity.getId()).build();
		});
		when(this.cardInDeckRepository.findByDeckIdIn(anyCollection())).thenReturn(List.of());
		when(this.deckCommanderRepository.findByDeckIdIn(anyCollection())).thenReturn(List.of());

		final DeckListResult result = this.deckService.getAllPage(20, 49, null, null, null, null, true, null, ADMIN);

		assertThat(result.getTotalCount()).isEqualTo(1_000);
		assertThat(result.getDecks()).hasSize(20);
		assertThat(result.getDecks().getFirst().getId()).isEqualTo(981L);
		assertThat(result.getDecks().getLast().getId()).isEqualTo(1_000L);
		verify(this.deckValidationService, times(10)).evaluateAll(anyList());
		verify(this.deckRepository, times(10)).searchVisible(isNull(), isNull(), isNull(), eq(1L), eq(true),
				any(Pageable.class));
	}

	@Test
	@DisplayName("Should cap the number of decks evaluated by a validation filter")
	void shouldCapValidationFilterScan() {
		final List<Long> evaluatedIds = new ArrayList<>();
		when(this.deckRepository.searchVisible(isNull(), isNull(), isNull(), eq(1L), eq(true), any(Pageable.class)))
			.thenAnswer(invocation -> {
				final Pageable requested = invocation.getArgument(5);
				final int first = requested.getPageNumber() * 100 + 1;
				final List<DeckEntity> content = IntStream.range(first, Math.min(first + 100, 1_002))
					.mapToObj(id -> summaryDeck((long) id, "Deck " + id))
					.toList();
				return new PageImpl<>(content, requested, 1_001);
			});
		when(this.deckValidationService.evaluateAll(anyList())).thenAnswer(invocation -> {
			final List<DeckEntity> batch = invocation.getArgument(0);
			batch.forEach(entity -> evaluatedIds.add(entity.getId()));
			return Map.of();
		});

		assertThatThrownBy(() -> this.deckService.getAllPage(10, 0, null, null, null, null, true, null, ADMIN))
			.isInstanceOf(InvalidQueryParameterException.class)
			.hasMessageContaining("too many visible decks")
			.hasMessageContaining("1000")
			.hasMessageContaining("narrow the filters");
		assertThat(evaluatedIds).hasSize(1_000);
		assertThat(evaluatedIds).doesNotContain(1_001L);
		verify(this.deckValidationService, times(10)).evaluateAll(anyList());
		verify(this.deckRepository, never()).searchVisible(isNull(), isNull(), isNull(), eq(1L), eq(true),
				eq(PageRequest.of(10, 100, Sort.by("id").ascending())));
	}

	@Test
	@DisplayName("Should return empty filtered summaries without evaluating an empty set")
	void shouldSkipValidationForEmptyFilteredSet() {
		when(this.deckRepository.searchVisible(isNull(), isNull(), isNull(), eq(1L), eq(true),
				eq(PageRequest.of(0, 100, Sort.by("id").ascending()))))
			.thenReturn(Page.empty(PageRequest.of(0, 100, Sort.by("id").ascending())));

		final DeckSummaryListResult summaries = this.deckService.getSummaryPage(10, 0, null, null, null, null, true,
				null, false, ADMIN);
		final DeckListResult decks = this.deckService.getAllPage(10, 0, null, null, null, null, true, null, ADMIN);

		assertThat(summaries.getDecks()).isEmpty();
		assertThat(summaries.getTotalCount()).isZero();
		assertThat(decks.getDecks()).isEmpty();
		assertThat(decks.getTotalCount()).isZero();
		verify(this.deckValidationService, never()).evaluateAll(anyList());
	}

	@Test
	@DisplayName("Should skip page validation when the requested page is empty")
	void shouldSkipPageValidationWhenRequestedPageIsEmpty() {
		when(this.deckRepository.searchVisible(isNull(), isNull(), isNull(), eq(1L), eq(true),
				any(Pageable.class))).thenReturn(Page.empty());

		final DeckSummaryListResult result = this.deckService.getSummaryPage(10, 0, null, null, null, null, null,
				null, true, ADMIN);

		assertThat(result.getDecks()).isEmpty();
		verify(this.deckValidationService, never()).evaluateAll(anyList());
	}

	@Test
	@DisplayName("Should treat a null issue list as having no issues")
	void shouldTreatNullIssueListAsNoIssues() {
		when(this.deckRepository.searchVisible(isNull(), isNull(), isNull(), eq(1L), eq(true),
				eq(PageRequest.of(0, 100, Sort.by("id").ascending()))))
			.thenReturn(new PageImpl<>(List.of(this.testDeckEntity),
					PageRequest.of(0, 100, Sort.by("id").ascending()), 1));
		final DeckValidationResult validation = DeckValidationResult.builder()
			.deckId(1L)
			.status(DeckStatus.DRAFT)
			.validationStatus(ValidationStatus.LEGAL)
			.issues(null)
			.build();
		when(this.deckValidationService.evaluateAll(List.of(this.testDeckEntity)))
			.thenReturn(Map.of(1L, validation));

		final DeckSummaryListResult result = this.deckService.getSummaryPage(10, 0, null, null, null, null, true,
				null, false, ADMIN);

		assertThat(result.getDecks()).isEmpty();
		assertThat(result.getTotalCount()).isZero();
	}

	@Test
	@DisplayName("Should treat a missing validation result as non-matching")
	void shouldTreatMissingValidationAsNonMatching() {
		when(this.deckRepository.searchVisible(isNull(), isNull(), isNull(), eq(1L), eq(true),
				eq(PageRequest.of(0, 100, Sort.by("id").ascending()))))
			.thenReturn(new PageImpl<>(List.of(this.testDeckEntity),
					PageRequest.of(0, 100, Sort.by("id").ascending()), 1));
		when(this.deckValidationService.evaluateAll(List.of(this.testDeckEntity))).thenReturn(Map.of());

		final DeckSummaryListResult result = this.deckService.getSummaryPage(10, 0, null, null, null, null, true,
				null, false, ADMIN);

		assertThat(result.getDecks()).isEmpty();
		assertThat(result.getTotalCount()).isZero();
	}

	@Test
	@DisplayName("Should forward an escaped name pattern to the repository")
	void shouldForwardEscapedNameFilter() {
		when(this.deckRepository.searchVisibleWithName(isNull(), isNull(), isNull(), eq("%100\\%%"), eq(1L), eq(true),
				any(Pageable.class))).thenReturn(Page.empty());

		final DeckSummaryListResult result = this.deckService.getSummaryPage(10, 0, null, null, null, " 100% ",
				null, null, false, ADMIN);

		assertThat(result.getDecks()).isEmpty();
		verify(this.deckRepository).searchVisibleWithName(null, null, null, "%100\\%%", 1L, true,
				Pageable.ofSize(10));
	}

	private static DeckEntity summaryDeck(Long id, String name) {
		final DeckEntity entity = new DeckEntity();
		entity.setId(id);
		entity.setName(name);
		entity.setUserId(1L);
		entity.setFormatId(1L);
		entity.setStatus(DeckStatus.DRAFT.getValue());
		entity.setIsPrivate(false);
		return entity;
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
		return new CardInDeckRepository.SectionCount() {
			@Override
			public Long getDeckId() {
				return deckId;
			}

			@Override
			public String getSection() {
				return section;
			}

			@Override
			public Long getQuantity() {
				return quantity;
			}
		};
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
	@DisplayName("Should set and clear the companion only for editable decks")
	void shouldSetAndClearCompanion() {
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.cardRepository.existsById(100L)).thenReturn(true);
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);

		final Deck result = this.deckService.setCompanion(1L, 100L);

		assertThat(result).isNotNull();
		assertThat(this.testDeckEntity.getCompanionCardId()).isEqualTo(100L);

		this.deckService.setCompanion(1L, null);

		assertThat(this.testDeckEntity.getCompanionCardId()).isNull();
		verify(this.cardRepository).existsById(100L);
		verifyNoMoreInteractions(this.cardRepository);
	}

	@Test
	@DisplayName("Should reject a missing companion card")
	void shouldRejectMissingCompanionCard() {
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.cardRepository.existsById(999L)).thenReturn(false);

		assertThatThrownBy(() -> this.deckService.setCompanion(1L, 999L))
				.isInstanceOf(CardNotFoundException.class)
				.hasMessageContaining("999");
	}

	@Test
	@DisplayName("Should reject changing the companion of a published deck")
	void shouldRejectPublishedCompanionChange() {
		this.testDeckEntity.setStatus(DeckStatus.PUBLISHED.getValue());
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(this.testDeckEntity));

		assertThatThrownBy(() -> this.deckService.setCompanion(1L, 100L))
				.isInstanceOf(InvalidDeckCompositionException.class)
				.hasMessageContaining("Published decks are read-only");
		verify(this.cardRepository, never()).existsById(anyLong());
	}

	@Test
	@DisplayName("Should return a pending deck to draft when the companion changes")
	void shouldResetPendingReviewWhenCompanionChanges() {
		this.testDeckEntity.setStatus(DeckStatus.PENDING_REVIEW.getValue());
		this.testDeckEntity.setSubmittedAt(LocalDateTime.now());
		this.testDeckEntity.setReviewedAt(LocalDateTime.now());
		this.testDeckEntity.setReviewedBy(5L);
		this.testDeckEntity.setReviewNote("Old note");
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.cardRepository.existsById(100L)).thenReturn(true);
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);

		this.deckService.setCompanion(1L, 100L);

		assertThat(this.testDeckEntity.getStatus()).isEqualTo(DeckStatus.DRAFT.getValue());
		assertThat(this.testDeckEntity.getSubmittedAt()).isNull();
		assertThat(this.testDeckEntity.getReviewedAt()).isNull();
		assertThat(this.testDeckEntity.getReviewedBy()).isNull();
		assertThat(this.testDeckEntity.getReviewNote()).isNull();
		assertThat(this.testDeckEntity.getCompanionCardId()).isEqualTo(100L);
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
		this.testDeckEntity.setCompanionCardId(55L);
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
		assertThat(captor.getValue().getCompanionCardId()).isEqualTo(55L);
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
	@DisplayName("Should duplicate a readable public deck to the current actor, not the supplied owner")
	void shouldUseCurrentActorForDuplicateOwnership() {
		this.testDeckEntity.setUserId(1L);
		this.testDeckEntity.setStatus(DeckStatus.PUBLISHED.getValue());
		this.testDeckEntity.setIsPrivate(false);
		final Actor caller = new Actor(7L, "caller", false);
		when(this.currentActorProvider.currentActorOrNull()).thenReturn(caller);
		when(this.currentActorProvider.requireActor()).thenReturn(caller);
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck.toBuilder()
				.userId(1L).status(DeckStatus.PUBLISHED).isPrivate(false).build());
		doCallRealMethod().when(this.deckAccessPolicy).requireRead(any(Deck.class), any());
		final DeckServiceImpl service = spy(this.deckService);
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.cardInDeckRepository.findByDeckId(1L)).thenReturn(List.of());
		when(this.deckCommanderRepository.findByDeckId(1L)).thenReturn(List.of());
		doReturn(new DeckService.DeckWithValidation(this.testDeck, null)).when(service)
				.createWithValidation(any(Deck.class));

		service.duplicateWithValidation(1L, "Copy", 99L);

		final ArgumentCaptor<Deck> captor = ArgumentCaptor.forClass(Deck.class);
		verify(service).createWithValidation(captor.capture());
		assertThat(captor.getValue().getUserId()).isEqualTo(7L);
	}

	@Test
	@DisplayName("Should hide a foreign private deck from duplicate service calls")
	void shouldHideForeignPrivateDeckFromDuplicate() {
		this.testDeckEntity.setUserId(1L);
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck.toBuilder()
				.userId(1L).status(DeckStatus.DRAFT).isPrivate(true).build());
		when(this.currentActorProvider.currentActorOrNull()).thenReturn(new Actor(7L, "stranger", false));
		doCallRealMethod().when(this.deckAccessPolicy).requireRead(any(Deck.class), any());
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(this.testDeckEntity));

		assertThatThrownBy(() -> this.deckService.duplicateWithValidation(1L, "Copy", 7L))
				.isInstanceOf(DeckNotFoundException.class);
		verify(this.cardInDeckRepository, never()).findByDeckId(1L);
	}

	@Test
	@DisplayName("Should preserve manual cover on shared copies and fall back when the card is absent")
	void shouldCopySharedDeckPreservingCover() {
		final DeckServiceImpl service = spy(this.deckService);
		this.testDeckEntity.setCoverCardId(100L);
		this.testDeckEntity.setCoverManual(true);
		final DeckEntity target = new DeckEntity();
		target.setId(9L);
		target.setName("Copy");
		final Deck copyDeck = this.testDeck.toBuilder().id(9L).name("Copy").build();
		final DeckService.DeckWithValidation copy = new DeckService.DeckWithValidation(copyDeck, null);
		doReturn(copy).when(service).createWithValidation(any(Deck.class));
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.deckRepository.findById(9L)).thenReturn(Optional.of(target));
		when(this.cardInDeckRepository.existsByDeckIdAndCardId(9L, 100L)).thenReturn(true);
		when(this.deckEntityMapper.toModel(target)).thenReturn(copyDeck);

		final DeckService.DeckWithValidation result = service.copySharedWithValidation(1L, "Copy", 7L);

		assertThat(result).isNotNull();
		assertThat(target.getCoverCardId()).isEqualTo(100L);
		assertThat(target.isCoverManual()).isTrue();

		when(this.cardInDeckRepository.existsByDeckIdAndCardId(9L, 100L)).thenReturn(false);
		assertThat(service.copySharedWithValidation(1L, "Copy", 7L)).isSameAs(copy);

		this.testDeckEntity.setCoverCardId(null);
		assertThat(service.copySharedWithValidation(1L, "Copy", 7L)).isSameAs(copy);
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
		final CardEntity existingCard = new CardEntity();
		existingCard.setId(10L);
		when(this.cardRepository.findAllById(anyIterable())).thenReturn(List.of(existingCard));

		// When
		this.deckService.create(newDeck);

		// Then
		final ArgumentCaptor<CardInDeckEntity> captor = ArgumentCaptor.forClass(CardInDeckEntity.class);
		verify(this.cardInDeckRepository).save(captor.capture());
		assertThat(captor.getValue().getSection()).isEqualTo("main");
		assertThat(captor.getValue().getQuantity()).isEqualTo(5);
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
	@DisplayName("Should reject an unknown deck card before replacing existing contents")
	void shouldRejectUnknownCardBeforeReplacingContents() {
		final Deck update = this.testDeck.toBuilder()
				.cards(List.of(new Deck.CardInDeck(null, 999L, null, 1, "main")))
				.commanderCardIds(null)
				.build();
		when(this.deckRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(this.testDeckEntity));

		assertThatThrownBy(() -> this.deckService.update(1L, update))
				.isInstanceOf(CardNotFoundException.class);

		verify(this.cardInDeckRepository, never()).deleteByDeckId(1L);
	}

	@Test
	@DisplayName("Should reject an unknown commander before replacing existing commanders")
	void shouldRejectUnknownCommanderBeforeReplacingCommanders() {
		final Deck update = this.testDeck.toBuilder()
				.cards(null)
				.commanderCardIds(List.of(999L))
				.build();
		when(this.deckRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(this.testDeckEntity));

		assertThatThrownBy(() -> this.deckService.update(1L, update))
				.isInstanceOf(CardNotFoundException.class);

		verify(this.deckCommanderRepository, never()).deleteByDeckId(1L);
	}

	private void stubSuccessfulDeckUpdate() {
		when(this.deckRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.deckRepository.save(any(DeckEntity.class))).thenReturn(this.testDeckEntity);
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
	@DisplayName("Should apply service-owned values and lifecycle transitions on update")
	void shouldApplyServiceOwnedValues_WhenUpdatingDeck() {
		final LocalDateTime created = LocalDateTime.of(2026, 1, 1, 10, 0);
		final LocalDateTime clientTimestamp = LocalDateTime.of(2000, 1, 1, 0, 0);
		this.testDeckEntity.setCreated(created);
		this.testDeckEntity.setModified(created.minusDays(1));
		this.testDeckEntity.setParentDeckId(21L);
		this.testDeckEntity.setShareUrl("https://example.test/legacy-share");
		this.testDeckEntity.setFolderId(22L);
		this.testDeckEntity.setCoverCardId(23L);
		this.testDeckEntity.setCoverManual(true);
		this.testDeckEntity.setStatus(DeckStatus.PENDING_REVIEW.getValue());
		this.testDeckEntity.setVersion(4L);
		this.testDeckEntity.setSubmittedAt(created.plusDays(1));
		this.testDeckEntity.setReviewedAt(created.plusDays(2));
		this.testDeckEntity.setReviewedBy(24L);
		this.testDeckEntity.setReviewNote("Existing review");
		final Deck request = Deck.builder()
				.id(999L)
				.name("Service edit")
				.created(clientTimestamp)
				.modified(clientTimestamp)
				.userId(999L)
				.parentDeckId(999L)
				.shareUrl("https://example.test/forged")
				.folderId(999L)
				.coverCardId(999L)
				.status(DeckStatus.PUBLISHED)
				.version(999L)
				.build();
		when(this.deckRepository.findByIdForUpdate(1L)).thenReturn(Optional.empty());
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.deckRepository.save(any(DeckEntity.class))).thenReturn(this.testDeckEntity);
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);
		when(this.cardInDeckRepository.findByDeckId(1L)).thenReturn(List.of());
		when(this.deckCommanderRepository.findByDeckId(1L)).thenReturn(List.of());
		when(this.deckValidationService.evaluate(any(DeckEntity.class), anyList(), anyMap(), anyList()))
				.thenReturn(validationResult());
		when(this.cardInDeckRepository.existsByDeckIdAndCardId(1L, 23L)).thenReturn(true);

		this.deckService.updateWithValidation(1L, request);

		final ArgumentCaptor<Deck> mappedDeck = ArgumentCaptor.forClass(Deck.class);
		verify(this.deckEntityMapper).updateEntity(mappedDeck.capture(), same(this.testDeckEntity));
		assertThat(mappedDeck.getValue().getId()).isEqualTo(1L);
		assertThat(mappedDeck.getValue().getUserId()).isEqualTo(1L);
		assertThat(mappedDeck.getValue().getCreated()).isEqualTo(created);
		assertThat(mappedDeck.getValue().getModified()).isNotEqualTo(clientTimestamp);
		assertThat(mappedDeck.getValue().getName()).isEqualTo("Service edit");
		assertThat(this.testDeckEntity.getStatus()).isEqualTo(DeckStatus.DRAFT.getValue());
		assertThat(this.testDeckEntity.getVersion()).isEqualTo(5L);
		assertThat(this.testDeckEntity.getParentDeckId()).isEqualTo(21L);
		assertThat(this.testDeckEntity.getShareUrl()).isEqualTo("https://example.test/legacy-share");
		assertThat(this.testDeckEntity.getFolderId()).isEqualTo(22L);
		assertThat(this.testDeckEntity.getCoverCardId()).isEqualTo(23L);
		assertThat(this.testDeckEntity.isCoverManual()).isTrue();
		assertThat(this.testDeckEntity.getSubmittedAt()).isNull();
		assertThat(this.testDeckEntity.getReviewedAt()).isNull();
		assertThat(this.testDeckEntity.getReviewedBy()).isNull();
		assertThat(this.testDeckEntity.getReviewNote()).isNull();
	}

	@Test
	@DisplayName("Should revalidate stored copy limits when PUT changes only the format")
	void shouldRevalidateStoredCopyLimits_WhenFormatOnlyUpdateExceedsLimit() {
		this.testDeckEntity.setVersion(1L);
		final CardInDeckEntity storedRow = CardInDeckEntity.builder().id(5L).deckId(1L).cardId(100L).quantity(4)
				.section("main").finish("nonfoil").build();
		when(this.cardInDeckRepository.findByDeckId(1L)).thenReturn(List.of(storedRow));
		when(this.deckValidationService.checkCopyLimits(eq(this.testDeckEntity), anyList(), anySet()))
				.thenAnswer(invocation -> {
					assertThat(this.testDeckEntity.getFormatId()).isEqualTo(2L);
					return Optional.of(new DeckValidationService.CopyLimitViolation("Bolt", 4, 1, 100L));
				});
		final Deck update = Deck.builder().name("Now Singleton").formatId(2L).build();

		assertThatThrownBy(() -> this.deckService.updateWithValidation(1L, update))
				.isInstanceOf(DuplicateCardException.class)
				.hasMessageContaining("Maximum allowed: 1");

		assertThat(this.testDeckEntity.getFormatId()).isEqualTo(1L);
		assertThat(this.testDeckEntity.getVersion()).isEqualTo(1L);
		verify(this.deckEntityMapper, never()).updateEntity(any(), any());
		verify(this.deckRepository, never()).save(any());
		verify(this.cardInDeckRepository, never()).deleteByDeckId(anyLong());
		verify(this.cardInDeckRepository, never()).save(any());
	}

	@Test
	@DisplayName("Should apply a legal format-only update without replacing stored cards")
	void shouldApplyCompatibleFormatOnlyUpdate_WithoutReplacingCards() {
		this.testDeckEntity.setVersion(1L);
		final CardInDeckEntity storedRow = CardInDeckEntity.builder().id(5L).deckId(1L).cardId(100L).quantity(4)
				.section("main").finish("nonfoil").build();
		when(this.cardInDeckRepository.findByDeckId(1L)).thenReturn(List.of(storedRow));
		when(this.cardInDeckRepository.findLatestNonLandMainCard(1L)).thenReturn(List.of(100L));
		when(this.cardRepository.findAllById(any())).thenReturn(List.of());
		when(this.deckCommanderRepository.findByDeckId(1L)).thenReturn(List.of());
		when(this.deckValidationService.checkCopyLimits(eq(this.testDeckEntity), anyList(), anySet()))
				.thenAnswer(invocation -> {
					assertThat(this.testDeckEntity.getFormatId()).isEqualTo(2L);
					return Optional.empty();
				});
		when(this.deckValidationService.evaluate(any(DeckEntity.class), anyList(), anyMap(), anyList()))
				.thenReturn(validationResult());
		when(this.deckRepository.save(any(DeckEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));
		doAnswer(invocation -> {
			final Deck requested = invocation.getArgument(0);
			final DeckEntity entity = invocation.getArgument(1);
			entity.setFormatId(requested.getFormatId());
			entity.setName(requested.getName());
			return null;
		}).when(this.deckEntityMapper).updateEntity(any(Deck.class), any(DeckEntity.class));
		final Deck update = Deck.builder().name("Compatible Format").formatId(2L).build();

		this.deckService.updateWithValidation(1L, update);

		assertThat(this.testDeckEntity.getFormatId()).isEqualTo(2L);
		assertThat(this.testDeckEntity.getName()).isEqualTo("Compatible Format");
		assertThat(this.testDeckEntity.getVersion()).isEqualTo(2L);
		verify(this.deckValidationService).checkCopyLimits(eq(this.testDeckEntity), eq(List.of(storedRow)),
				eq(Set.of(100L)));
		verify(this.deckRepository, times(1)).save(this.testDeckEntity);
		verify(this.cardInDeckRepository, never()).deleteByDeckId(anyLong());
		verify(this.cardInDeckRepository, never()).save(any());
	}

	@Test
	@DisplayName("Should reject a format-only update to an unknown format before writing")
	void shouldRejectFormatOnlyUpdate_WhenFormatDoesNotExist() {
		this.testDeckEntity.setVersion(1L);
		when(this.cardInDeckRepository.findByDeckId(1L)).thenReturn(List.of());
		when(this.deckValidationService.checkCopyLimits(eq(this.testDeckEntity), anyList(), anySet()))
				.thenThrow(new FormatNotFoundException(999L));
		final Deck update = Deck.builder().name("Missing Format").formatId(999L).build();

		assertThatThrownBy(() -> this.deckService.updateWithValidation(1L, update))
				.isInstanceOf(FormatNotFoundException.class)
				.hasMessageContaining("999");

		assertThat(this.testDeckEntity.getFormatId()).isEqualTo(1L);
		assertThat(this.testDeckEntity.getVersion()).isEqualTo(1L);
		verify(this.deckEntityMapper, never()).updateEntity(any(), any());
		verify(this.deckRepository, never()).save(any());
		verify(this.cardInDeckRepository, never()).deleteByDeckId(anyLong());
	}

	@Test
	@DisplayName("Should throw exception when updating non-existent deck")
	void shouldThrowException_WhenUpdatingNonExistentDeck() {
		// Given
		when(this.deckRepository.findById(999L)).thenReturn(Optional.empty());

		// When/Then
		assertThatThrownBy(() -> this.deckService.update(999L, this.testDeck)).isInstanceOf(DeckNotFoundException.class)
				.hasMessageContaining("Deck not found with id: 999");

		verify(this.deckRepository).findByIdForUpdate(999L);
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
	@DisplayName("Should refuse to add or remove cards on a published deck")
	void shouldRefuseCardChangesOnPublishedDeck() {
		// Given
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
	@DisplayName("Should reject an illegal pending deck instead of blocking the queue")
	void shouldRejectIllegalPendingDeck() {
		this.useReviewerContext();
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
		this.useReviewerContext();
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
		this.useReviewerContext();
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
		this.useReviewerContext();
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
	@DisplayName("Should treat a blank finish as nonfoil")
	void shouldTreatBlankFinishAsNonfoil() {
		// Given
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
		this.useReviewerContext();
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
		this.useReviewerContext();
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
	@DisplayName("Should add card to different sections independently")
	void shouldAddCardToDifferentSections() {
		// Given
		final Long deckId = 1L;
		final Long cardId = 100L;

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

		// When/Then
		assertThatThrownBy(() -> this.deckService.addCard(999L, 100L, 4, "main", null))
				.isInstanceOf(DeckNotFoundException.class).hasMessageContaining("Deck not found with id: 999");

		verify(this.deckRepository).findByIdForUpdate(999L);
		verify(this.cardInDeckRepository, never()).save(any());
	}

	@Test
	@DisplayName("Should throw exception when adding card with invalid quantity")
	void shouldThrowException_WhenAddingCardWithInvalidQuantity() {
		// Given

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
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(this.testDeckEntity));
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
	@DisplayName("Should throw exception when removing card from non-existent deck")
	void shouldThrowException_WhenRemovingCardFromNonExistentDeck() {
		// Given

		// When/Then
		assertThatThrownBy(() -> this.deckService.removeCard(999L, 100L, 1, "main", null))
				.isInstanceOf(DeckNotFoundException.class).hasMessageContaining("Deck not found with id: 999");

		verify(this.deckRepository).findByIdForUpdate(999L);
		verify(this.cardInDeckRepository, never()).deleteByDeckIdAndCardIdAndSectionAndFinish(any(), any(), any(), any());
	}

	@Test
	@DisplayName("Should throw exception when removing non-existent card from deck")
	void shouldThrowException_WhenRemovingNonExistentCard() {
		// Given
		final Long deckId = 1L;
		final Long cardId = 999L;
		final String section = "main";

		when(this.deckRepository.findById(deckId)).thenReturn(Optional.of(this.testDeckEntity));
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
	@DisplayName("Should reject adding a non-existent card")
	void shouldThrowException_WhenAddingNonExistentCard() {
		// Given
		when(this.cardRepository.existsById(100L)).thenReturn(false);

		// When/Then
		assertThatThrownBy(() -> this.deckService.addCard(1L, 100L, 4, "main", null))
				.isInstanceOf(CardNotFoundException.class)
				.hasMessageContaining("Card not found with id: 100");

		verify(this.cardInDeckRepository, never()).save(any());
	}

	@Test
	@DisplayName("Should require a note for null and blank rejections")
	void shouldRequireNoteWhenRejectingNullOrBlank() {
		this.useReviewerContext();
		this.testDeckEntity.setStatus(DeckStatus.PENDING_REVIEW.getValue());
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(this.testDeckEntity));

		assertThatThrownBy(() -> this.deckService.review(1L, DeckReviewDecision.REJECT, null, 7L))
			.isInstanceOf(InvalidDeckCompositionException.class)
			.hasMessageContaining("rejection note");
		assertThatThrownBy(() -> this.deckService.review(1L, DeckReviewDecision.REJECT, "   ", 7L))
			.isInstanceOf(InvalidDeckCompositionException.class)
			.hasMessageContaining("rejection note");
		verify(this.notificationService, never()).notifyReview(any(), any(), any(), any());
	}

	@Test
	@DisplayName("Should forward both anonymous and signed-in viewers to visibility")
	void shouldForwardViewersToVisibilityFilter() {
		when(this.deckRepository.searchVisible(isNull(), isNull(), isNull(), isNull(), eq(false),
				any(Pageable.class))).thenReturn(Page.empty());
		when(this.deckRepository.searchVisible(eq(4L), isNull(), eq("draft"), eq(4L), eq(false),
				any(Pageable.class))).thenReturn(Page.empty());

		final Actor viewer = new Actor(4L, "janedoe", false);
		assertThat(this.deckService.getAll(10, 0, null, null, null, null)).isEmpty();
		assertThat(this.deckService.getAll(10, 0, 4L, null, DeckStatus.DRAFT, viewer)).isEmpty();

		verify(this.deckRepository).searchVisible(null, null, null, null, false, Pageable.ofSize(10));
		verify(this.deckRepository).searchVisible(4L, null, "draft", 4L, false, Pageable.ofSize(10));
		verify(this.currentActorProvider, never()).currentActorOrNull();
	}

	private void useReviewerContext() {
		when(this.currentActorProvider.requireActor()).thenReturn(new Actor(7L, "reviewer", true));
	}

	// ==================== EDITOR OPS (MOVE, ABSOLUTE QUANTITY, VERSION) ====================

	@Test
	@DisplayName("Should move a partial quantity and merge into the destination row")
	void shouldMovePartialQuantityAndMergeDestination() {
		final LocalDateTime sourceAdded = LocalDateTime.of(2025, 3, 1, 10, 0);
		final LocalDateTime destinationAdded = LocalDateTime.of(2025, 3, 2, 11, 0);
		final CardInDeckEntity source = CardInDeckEntity.builder().id(1L).deckId(1L).cardId(100L).quantity(4)
				.section("main").finish("nonfoil").addedAt(sourceAdded).build();
		final CardInDeckEntity destination = CardInDeckEntity.builder().id(2L).deckId(1L).cardId(100L).quantity(1)
				.section("sideboard").finish("foil").addedAt(destinationAdded).build();

		when(this.deckRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.cardInDeckRepository.findByDeckIdAndCardIdAndSectionAndFinish(1L, 100L, "main", "nonfoil"))
				.thenReturn(Optional.of(source));
		when(this.cardInDeckRepository.findByDeckIdAndCardIdAndSectionAndFinish(1L, 100L, "sideboard", "foil"))
				.thenReturn(Optional.of(destination));
		when(this.cardInDeckRepository.findByDeckId(1L)).thenReturn(List.of(source, destination));
		when(this.cardRepository.findAllById(anyCollection())).thenReturn(List.of());
		when(this.deckCommanderRepository.findByDeckId(1L)).thenReturn(List.of());
		when(this.deckValidationService.evaluate(eq(this.testDeckEntity), anyList(), anyMap(), anyList()))
				.thenReturn(validationResult());
		when(this.deckValidationService.checkCopyLimit(eq(this.testDeckEntity), anyList(), eq(100L), eq("sideboard")))
				.thenReturn(Optional.empty());
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);
		when(this.cardInDeckRepository.save(any(CardInDeckEntity.class))).thenAnswer(inv -> inv.getArgument(0));

		final Deck result = this.deckService.moveCard(1L, 100L, "main", "nonfoil", "sideboard", "foil", 2);

		assertThat(result).isNotNull();
		assertThat(source.getQuantity()).isEqualTo(2);
		assertThat(source.getAddedAt()).isEqualTo(sourceAdded);
		assertThat(destination.getQuantity()).isEqualTo(3);
		assertThat(destination.getAddedAt()).isEqualTo(destinationAdded);
		assertThat(this.testDeckEntity.getVersion()).isEqualTo(2L);
		verify(this.cardInDeckRepository, times(2)).save(any(CardInDeckEntity.class));
		verify(this.cardInDeckRepository).flush();
	}

	@Test
	@DisplayName("Should delete an emptied source row and create the destination preserving added_at")
	void shouldMoveWholeRowToNewDestination() {
		final LocalDateTime sourceAdded = LocalDateTime.of(2025, 3, 1, 10, 0);
		final CardInDeckEntity source = CardInDeckEntity.builder().id(1L).deckId(1L).cardId(100L).quantity(2)
				.section("main").finish("nonfoil").addedAt(sourceAdded).build();

		when(this.deckRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.cardInDeckRepository.findByDeckIdAndCardIdAndSectionAndFinish(1L, 100L, "main", "nonfoil"))
				.thenReturn(Optional.of(source));
		when(this.cardInDeckRepository.findByDeckIdAndCardIdAndSectionAndFinish(1L, 100L, "sideboard", "etched"))
				.thenReturn(Optional.empty());
		when(this.cardInDeckRepository.findByDeckId(1L)).thenReturn(List.of(source));
		when(this.cardRepository.findAllById(anyCollection())).thenReturn(List.of());
		when(this.deckCommanderRepository.findByDeckId(1L)).thenReturn(List.of());
		when(this.deckValidationService.evaluate(eq(this.testDeckEntity), anyList(), anyMap(), anyList()))
				.thenReturn(validationResult());
		when(this.deckValidationService.checkCopyLimit(eq(this.testDeckEntity), anyList(), eq(100L), eq("sideboard")))
				.thenReturn(Optional.empty());
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);

		this.deckService.moveCard(1L, 100L, "main", "nonfoil", "sideboard", "etched", null);

		verify(this.cardInDeckRepository).deleteByDeckIdAndCardIdAndSectionAndFinish(1L, 100L, "main", "nonfoil");
		verify(this.cardInDeckRepository, never()).delete(source);
		final ArgumentCaptor<CardInDeckEntity> captor = ArgumentCaptor.forClass(CardInDeckEntity.class);
		verify(this.cardInDeckRepository).save(captor.capture());
		assertThat(captor.getValue().getSection()).isEqualTo("sideboard");
		assertThat(captor.getValue().getFinish()).isEqualTo("etched");
		assertThat(captor.getValue().getQuantity()).isEqualTo(2);
		assertThat(captor.getValue().getAddedAt()).isEqualTo(sourceAdded);
		assertThat(this.testDeckEntity.getVersion()).isEqualTo(2L);
	}

	@Test
	@DisplayName("Should reject invalid move identities, source rows and quantities")
	void shouldRejectInvalidMoves() {
		final CardInDeckEntity source = CardInDeckEntity.builder().id(1L).deckId(1L).cardId(100L).quantity(4)
				.section("main").finish("nonfoil").build();
		when(this.deckRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.cardInDeckRepository.findByDeckIdAndCardIdAndSectionAndFinish(1L, 100L, "main", "nonfoil"))
				.thenReturn(Optional.of(source));
		when(this.cardInDeckRepository.findByDeckIdAndCardIdAndSectionAndFinish(1L, 100L, "main", "foil"))
				.thenReturn(Optional.empty());

		assertThatThrownBy(() -> this.deckService.moveCard(1L, null, "main", "nonfoil", "sideboard", "nonfoil",
				null)).isInstanceOf(InvalidDeckCompositionException.class).hasMessageContaining("Card id");
		assertThatThrownBy(() -> this.deckService.moveCard(1L, 100L, "graveyard", "nonfoil", "sideboard", "nonfoil",
				null)).isInstanceOf(InvalidDeckCompositionException.class).hasMessageContaining("Invalid section");
		assertThatThrownBy(() -> this.deckService.moveCard(1L, 100L, "main", "nonfoil", "main", "nonfoil", null))
				.isInstanceOf(InvalidDeckCompositionException.class).hasMessageContaining("identical");
		assertThatThrownBy(() -> this.deckService.moveCard(1L, 100L, "main", "foil", "sideboard", "nonfoil", null))
				.isInstanceOf(InvalidDeckCompositionException.class).hasMessageContaining("not found");
		assertThatThrownBy(() -> this.deckService.moveCard(1L, 100L, "main", "nonfoil", "sideboard", "nonfoil",
				0)).isInstanceOf(InvalidDeckCompositionException.class).hasMessageContaining("greater than 0");
		assertThatThrownBy(() -> this.deckService.moveCard(1L, 100L, "main", "nonfoil", "sideboard", "nonfoil",
				10_000)).isInstanceOf(InvalidDeckCompositionException.class).hasMessageContaining("at most 9999");
		assertThatThrownBy(() -> this.deckService.moveCard(1L, 100L, "main", "nonfoil", "sideboard", "nonfoil",
				5)).isInstanceOf(InvalidDeckCompositionException.class).hasMessageContaining("exceeds");

		assertThat(this.testDeckEntity.getVersion()).isEqualTo(1L);
		verify(this.cardInDeckRepository, never()).save(any());
		verify(this.cardInDeckRepository, never()).delete(any());
	}

	@Test
	@DisplayName("Should reject a move that would exceed the copy limit without writing")
	void shouldRejectMoveExceedingCopyLimit() {
		final CardInDeckEntity source = CardInDeckEntity.builder().id(1L).deckId(1L).cardId(100L).quantity(2)
				.section("main").finish("nonfoil").build();
		when(this.deckRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.cardInDeckRepository.findByDeckIdAndCardIdAndSectionAndFinish(1L, 100L, "main", "nonfoil"))
				.thenReturn(Optional.of(source));
		when(this.cardInDeckRepository.findByDeckIdAndCardIdAndSectionAndFinish(1L, 100L, "sideboard", "nonfoil"))
				.thenReturn(Optional.empty());
		when(this.cardInDeckRepository.findByDeckId(1L)).thenReturn(List.of(source));
		when(this.deckValidationService.checkCopyLimit(eq(this.testDeckEntity), anyList(), eq(100L), eq("sideboard")))
				.thenReturn(Optional.of(new DeckValidationService.CopyLimitViolation("Bolt", 5, 4)));

		assertThatThrownBy(() -> this.deckService.moveCard(1L, 100L, "main", "nonfoil", "sideboard", "nonfoil", 1))
				.isInstanceOf(DuplicateCardException.class).hasMessageContaining("Maximum allowed: 4");

		assertThat(this.testDeckEntity.getVersion()).isEqualTo(1L);
		verify(this.cardInDeckRepository, never()).save(any());
		verify(this.cardInDeckRepository, never()).delete(any());
		verify(this.cardInDeckRepository, never()).flush();
	}

	@Test
	@DisplayName("Should set the absolute quantity and bump version once")
	void shouldSetAbsoluteQuantity() {
		final LocalDateTime added = LocalDateTime.of(2025, 4, 1, 9, 0);
		final CardInDeckEntity row = CardInDeckEntity.builder().id(1L).deckId(1L).cardId(100L).quantity(2)
				.section("main").finish("nonfoil").addedAt(added).build();
		when(this.deckRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.cardInDeckRepository.findByDeckIdAndCardIdAndSectionAndFinish(1L, 100L, "main", "nonfoil"))
				.thenReturn(Optional.of(row));
		when(this.cardInDeckRepository.findByDeckId(1L)).thenReturn(List.of(row));
		when(this.cardRepository.findAllById(anyCollection())).thenReturn(List.of());
		when(this.deckCommanderRepository.findByDeckId(1L)).thenReturn(List.of());
		when(this.deckValidationService.evaluate(eq(this.testDeckEntity), anyList(), anyMap(), anyList()))
				.thenReturn(validationResult());
		when(this.deckValidationService.checkCopyLimit(eq(this.testDeckEntity), anyList(), eq(100L), eq("main")))
				.thenReturn(Optional.empty());
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);
		when(this.cardInDeckRepository.save(any(CardInDeckEntity.class))).thenAnswer(inv -> inv.getArgument(0));

		final Deck result = this.deckService.setCardQuantity(1L, 100L, 3, "main", "nonfoil");

		assertThat(result).isNotNull();
		assertThat(row.getQuantity()).isEqualTo(3);
		assertThat(row.getAddedAt()).isEqualTo(added);
		assertThat(this.testDeckEntity.getVersion()).isEqualTo(2L);
		verify(this.cardInDeckRepository).flush();
	}

	@Test
	@DisplayName("Should reject invalid absolute quantity requests and copy limit violations")
	void shouldRejectInvalidAbsoluteQuantities() {
		final CardInDeckEntity row = CardInDeckEntity.builder().id(1L).deckId(1L).cardId(100L).quantity(2)
				.section("main").finish("nonfoil").build();
		when(this.deckRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.cardInDeckRepository.findByDeckIdAndCardIdAndSectionAndFinish(1L, 100L, "main", "nonfoil"))
				.thenReturn(Optional.of(row));
		when(this.cardInDeckRepository.findByDeckIdAndCardIdAndSectionAndFinish(1L, 999L, "main", "nonfoil"))
				.thenReturn(Optional.empty());

		assertThatThrownBy(() -> this.deckService.setCardQuantity(1L, null, 2, "main", "nonfoil"))
				.isInstanceOf(InvalidDeckCompositionException.class).hasMessageContaining("Card id");
		assertThatThrownBy(() -> this.deckService.setCardQuantity(1L, 100L, null, "main", "nonfoil"))
				.isInstanceOf(InvalidDeckCompositionException.class).hasMessageContaining("greater than 0");
		assertThatThrownBy(() -> this.deckService.setCardQuantity(1L, 100L, 0, "main", "nonfoil"))
				.isInstanceOf(InvalidDeckCompositionException.class).hasMessageContaining("greater than 0");
		assertThatThrownBy(() -> this.deckService.setCardQuantity(1L, 100L, 10_000, "main", "nonfoil"))
				.isInstanceOf(InvalidDeckCompositionException.class).hasMessageContaining("at most 9999");
		assertThatThrownBy(() -> this.deckService.setCardQuantity(1L, 100L, 2, "graveyard", "nonfoil"))
				.isInstanceOf(InvalidDeckCompositionException.class).hasMessageContaining("Invalid section");
		assertThatThrownBy(() -> this.deckService.setCardQuantity(1L, 100L, 2, "main", "shiny"))
				.isInstanceOf(InvalidDeckCompositionException.class).hasMessageContaining("Invalid finish");
		assertThatThrownBy(() -> this.deckService.setCardQuantity(1L, 999L, 2, "main", "nonfoil"))
				.isInstanceOf(InvalidDeckCompositionException.class).hasMessageContaining("not found");

		when(this.cardInDeckRepository.findByDeckId(1L)).thenReturn(List.of(row));
		when(this.deckValidationService.checkCopyLimit(eq(this.testDeckEntity), anyList(), eq(100L), eq("main")))
				.thenReturn(Optional.of(new DeckValidationService.CopyLimitViolation("Bolt", 5, 4)));
		assertThatThrownBy(() -> this.deckService.setCardQuantity(1L, 100L, 5, "main", "nonfoil"))
				.isInstanceOf(DuplicateCardException.class).hasMessageContaining("Maximum allowed: 4");

		assertThat(this.testDeckEntity.getVersion()).isEqualTo(1L);
		verify(this.cardInDeckRepository, never()).save(any());
		verify(this.cardInDeckRepository, never()).flush();
	}

	@Test
	@DisplayName("Should enforce matching If-Match versions and increment exactly once on success")
	void shouldEnforceExpectedVersionOnWrites() {
		this.testDeckEntity.setVersion(2L);
		when(this.deckRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.deckRepository.save(any(DeckEntity.class))).thenAnswer(inv -> inv.getArgument(0));
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);
		final Deck updated = this.testDeck.toBuilder().name("Versioned").build();

		this.deckService.updateWithValidation(1L, updated, 2L);

		assertThat(this.testDeckEntity.getVersion()).isEqualTo(3L);
		verify(this.deckRepository, times(1)).save(any(DeckEntity.class));

		assertThatThrownBy(() -> this.deckService.updateWithValidation(1L, updated, 2L))
				.isInstanceOf(StaleDeckVersionException.class)
				.hasMessageContaining("expected 2, current 3");
		verify(this.deckRepository, times(1)).save(any(DeckEntity.class));
		assertThat(this.testDeckEntity.getVersion()).isEqualTo(3L);
	}

	@Test
	@DisplayName("Should cover null versions and version checks on companion and delete")
	void shouldHandleVersionEdgeCases() {
		this.testDeckEntity.setVersion(null);
		when(this.deckRepository.existsById(1L)).thenReturn(true);
		when(this.deckRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(this.testDeckEntity));
		when(this.cardRepository.existsById(100L)).thenReturn(true);
		when(this.deckEntityMapper.toModel(this.testDeckEntity)).thenReturn(this.testDeck);

		this.deckService.setCompanionWithValidation(1L, 100L, 1L);
		assertThat(this.testDeckEntity.getVersion()).isEqualTo(2L);

		assertThatThrownBy(() -> this.deckService.setCompanionWithValidation(1L, 100L, 1L))
				.isInstanceOf(StaleDeckVersionException.class);
		verify(this.cardRepository, times(1)).existsById(100L);

		assertThatThrownBy(() -> this.deckService.deleteById(1L, 1L))
				.isInstanceOf(StaleDeckVersionException.class);
		verify(this.deckRepository, never()).delete(any());

		assertThat(this.deckService.deleteById(1L, 2L)).isTrue();
		verify(this.deckRepository).delete(this.testDeckEntity);
	}

	private static DeckEntity deckEntity(Long id, Long ownerId, DeckStatus status, boolean isPrivate) {
		final DeckEntity entity = new DeckEntity();
		entity.setId(id);
		entity.setUserId(ownerId);
		entity.setFormatId(1L);
		entity.setStatus(status.getValue());
		entity.setIsPrivate(isPrivate);
		return entity;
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

	private static DeckValidationResult validationForDeck(long deckId, boolean hasIssues) {
		final List<DeckIssue> issues = hasIssues
				? List.of(DeckIssue.builder().severity(IssueSeverity.ERROR).code(DeckIssueCode.DECK_TOO_SMALL)
						.message("small").build())
				: List.of();
		return DeckValidationResult.builder()
				.deckId(deckId)
				.status(DeckStatus.DRAFT)
				.validationStatus(hasIssues ? ValidationStatus.ILLEGAL : ValidationStatus.LEGAL)
				.issues(issues)
				.build();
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
