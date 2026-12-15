package com.deckbuilder.mtgdeckbuilder.contract;

import com.deckbuilder.apigenerator.openapi.api.model.DeckDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CompleteDeckDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckListResponseDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckSummaryDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckSummaryListResponseDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckCardRequestDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckCopyRequestDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckCoverRequestDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckFolderRequestDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckReviewRequestDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckValidationDTO;
import com.deckbuilder.mtgdeckbuilder.application.DeckService;
import com.deckbuilder.mtgdeckbuilder.application.implement.DeckAccessPolicy;
import com.deckbuilder.mtgdeckbuilder.contract.mapper.DeckMapper;
import com.deckbuilder.mtgdeckbuilder.contract.mapper.DeckValidationMapper;
import com.deckbuilder.mtgdeckbuilder.infrastructure.config.PaginationConfig;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.DeckNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.ForbiddenOperationException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidDeckCompositionException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.CurrentActorProvider;
import com.deckbuilder.mtgdeckbuilder.model.Actor;
import com.deckbuilder.mtgdeckbuilder.model.Deck;
import com.deckbuilder.mtgdeckbuilder.model.DeckListResult;
import com.deckbuilder.mtgdeckbuilder.model.DeckReviewDecision;
import com.deckbuilder.mtgdeckbuilder.model.DeckStatus;
import com.deckbuilder.mtgdeckbuilder.model.DeckSummary;
import com.deckbuilder.mtgdeckbuilder.model.DeckSummaryListResult;
import com.deckbuilder.mtgdeckbuilder.model.DeckValidationResult;
import com.deckbuilder.mtgdeckbuilder.model.ValidationStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Deck Controller Tests")
class DeckControllerTest {

	@Mock
	private DeckService deckService;

	@Mock
	private DeckMapper deckMapper;

	@Mock
	private DeckValidationMapper deckValidationMapper;

	@Mock
	private CurrentActorProvider currentActorProvider;

	@Mock
	private DeckAccessPolicy deckAccessPolicy;

	@Spy
	private PaginationConfig paginationConfig = new PaginationConfig();

	@InjectMocks
	private DeckController deckController;

	private static final Actor ACTOR = new Actor(1L, "testuser", false);

	private Deck testDeck;
    private CompleteDeckDTO testCompleteDeckDTO;

	@BeforeEach
	void setUp() {
		lenient().when(this.currentActorProvider.currentActorOrNull()).thenReturn(ACTOR);
		lenient().when(this.currentActorProvider.requireActor()).thenReturn(ACTOR);
		this.testDeck = Deck.builder().id(1L).name("Test Deck").description("A test deck").userId(1L).formatId(1L)
				.isPrivate(false).created(LocalDateTime.now()).modified(LocalDateTime.now()).build();
		lenient().when(this.deckService.findHeader(1L)).thenReturn(Optional.of(this.testDeck));


        this.testCompleteDeckDTO = CompleteDeckDTO.builder().id(1).deck_name("Test Deck").description("A test deck").user_id(1)
				.format(1).creation_date(LocalDateTime.now())
				.last_modification(LocalDateTime.now()).build();
	}

	@Test
	@DisplayName("Should list all decks with default pagination")
	void shouldListAllDecks_WithDefaultPagination() {
		// Given
		final Deck deck2 = this.testDeck.toBuilder().id(2L).name("Deck 2").build();
		final CompleteDeckDTO deckDTO2 = CompleteDeckDTO.builder().id(2).deck_name("Deck 2").user_id(1).format(1)
				.build();

		when(this.deckService.getAllPage(20, 0, null, null, null, ACTOR))
				.thenReturn(DeckListResult.of(Arrays.asList(this.testDeck, deck2), 2));
		when(this.deckMapper.toCompleteDecksDTO(anyList())).thenReturn(Arrays.asList(this.testCompleteDeckDTO, deckDTO2));

		// When
		final ResponseEntity<DeckListResponseDTO> response = this.deckController.listDecks(null, null, null, null,
				null);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody().getDecks()).hasSize(2);
		assertThat(response.getBody().getDecks().getFirst().getDeck_name()).isEqualTo("Test Deck");
		assertThat(response.getBody().getTotal_count()).isEqualTo(2);
		verify(this.deckService).getAllPage(20, 0, null, null, null, ACTOR);
	}

	@Test
	@DisplayName("Should list decks with custom pagination")
	void shouldListDecks_WithCustomPagination() {
		// Given
		when(this.deckService.getAllPage(20, 1, null, null, null, ACTOR))
				.thenReturn(DeckListResult.of(Collections.singletonList(this.testDeck), 1));
		when(this.deckMapper.toCompleteDecksDTO(anyList())).thenReturn(Collections.singletonList(this.testCompleteDeckDTO));

		// When
		final ResponseEntity<DeckListResponseDTO> response = this.deckController.listDecks(20, 1, null, null, null);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody().getDecks()).hasSize(1);
		verify(this.deckService).getAllPage(20, 1, null, null, null, ACTOR);
	}

	@Test
	@DisplayName("Should filter decks by pending review status")
	void shouldFilterPendingReviewDecks() {
		// Given
		when(this.deckService.getAllPage(20, 0, null, null, DeckStatus.PENDING_REVIEW, ACTOR))
			.thenReturn(DeckListResult.of(Collections.singletonList(this.testDeck), 1));
		when(this.deckMapper.toCompleteDecksDTO(anyList()))
			.thenReturn(Collections.singletonList(this.testCompleteDeckDTO));

		// When
		final ResponseEntity<DeckListResponseDTO> response = this.deckController.listDecks(null, null, null, null,
				"pending_review");

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		verify(this.deckService).getAllPage(20, 0, null, null, DeckStatus.PENDING_REVIEW, ACTOR);
	}

	@Test
	@DisplayName("Should set a deck cover")
	void shouldSetDeckCover() {
		// Given
		final Deck updated = this.testDeck.toBuilder().coverCardId(100L).build();
		final DeckDTO updatedDTO = DeckDTO.builder().id(1).deck_name("Test Deck").user_id(1).format(1).build();
		final DeckCoverRequestDTO request = DeckCoverRequestDTO.builder().card_id(100).build();

		when(this.currentActorProvider.currentActorOrNull()).thenReturn(ACTOR);
		when(this.deckService.findHeader(1L)).thenReturn(Optional.of(this.testDeck));
		when(this.deckService.setCoverWithValidation(1L, 100L))
			.thenReturn(new DeckService.DeckWithValidation(updated, validation()));
		when(this.deckMapper.toDeckDTO(eq(updated), any(DeckValidationResult.class))).thenReturn(updatedDTO);

		// When
		final ResponseEntity<DeckDTO> response = this.deckController.setDeckCover(1, request);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		verify(this.deckAccessPolicy).requireWrite(this.testDeck, ACTOR);
		verify(this.deckService).setCoverWithValidation(1L, 100L);
	}

	@Test
	@DisplayName("Should filter decks by owner, format and status")
	void shouldFilterDecks() {
		// Given
		when(this.deckService.getAllPage(20, 0, 5L, 2L, DeckStatus.PUBLISHED, ACTOR))
			.thenReturn(DeckListResult.of(Collections.singletonList(this.testDeck), 1));
		when(this.deckMapper.toCompleteDecksDTO(anyList())).thenReturn(Collections.singletonList(this.testCompleteDeckDTO));

		// When
		final ResponseEntity<DeckListResponseDTO> response = this.deckController.listDecks(null, null, 5, 2,
				"published");

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		verify(this.deckService).getAllPage(20, 0, 5L, 2L, DeckStatus.PUBLISHED, ACTOR);
	}

	@Test
	@DisplayName("Should accept the draft status filter case-insensitively")
	void shouldAcceptDraftStatusFilter() {
		// Given
		when(this.deckService.getAllPage(20, 0, null, null, DeckStatus.DRAFT, ACTOR))
			.thenReturn(DeckListResult.of(Collections.singletonList(this.testDeck), 1));
		when(this.deckMapper.toCompleteDecksDTO(anyList())).thenReturn(Collections.singletonList(this.testCompleteDeckDTO));

		// When
		final ResponseEntity<DeckListResponseDTO> response = this.deckController.listDecks(null, null, null, null,
				"DRAFT");

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		verify(this.deckService).getAllPage(20, 0, null, null, DeckStatus.DRAFT, ACTOR);
	}

	@Test
	@DisplayName("Should reject an unknown deck status filter")
	void shouldRejectUnknownStatusFilter() {
		assertThatThrownBy(() -> this.deckController.listDecks(null, null, null, null, "archived"))
			.isInstanceOf(InvalidDeckCompositionException.class)
			.hasMessageContaining("Invalid status");

		verify(this.deckService, never()).getAll(anyInt(), anyInt(), any(), any(), any(), any());
	}

	@Test
	@DisplayName("Should list deck summaries with default pagination")
	void shouldListDeckSummariesWithDefaults() {
		// Given
		final LocalDateTime created = LocalDateTime.of(2026, 11, 2, 18, 21, 4);
		final LocalDateTime modified = LocalDateTime.of(2026, 12, 7, 10, 2, 44);
		final DeckSummary summary = DeckSummary.builder()
			.id(12L).userId(3L).deckName("Dragones de demo").formatId(1L)
			.status(DeckStatus.DRAFT).isPrivate(true).created(created).modified(modified)
			.mainCount(60).sideboardCount(15).maybeboardCount(0).build();
		final DeckSummaryDTO dto = DeckSummaryDTO.builder()
			.id(12).user_id(3).deck_name("Dragones de demo").format(1)
			.status(DeckSummaryDTO.Status.DRAFT)
			.creation_date(created).last_modification(modified)
			.main_count(60).sideboard_count(15).maybeboard_count(0).build();
		when(this.deckService.getSummaryPage(20, 0, null, null, null, ACTOR))
			.thenReturn(DeckSummaryListResult.of(List.of(summary), 1));
		when(this.deckMapper.toDeckSummaryDTOs(List.of(summary))).thenReturn(List.of(dto));

		// When
		final ResponseEntity<DeckSummaryListResponseDTO> response =
			this.deckController.listDeckSummaries(null, null, null, null, null);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody()).isNotNull();
		assertThat(response.getBody().getTotal_count()).isEqualTo(1);
		assertThat(response.getBody().getDecks()).hasSize(1);
		assertThat(response.getBody().getDecks().getFirst().getDeck_name()).isEqualTo("Dragones de demo");
		assertThat(response.getBody().getDecks().getFirst().getMain_count()).isEqualTo(60);
		assertThat(response.getBody().getPage_info().getCurrent_page()).isZero();
		assertThat(response.getBody().getPage_info().getPage_size()).isEqualTo(20);
		verify(this.deckService).getSummaryPage(20, 0, null, null, null, ACTOR);
	}

	@Test
	@DisplayName("Should forward summary filters")
	void shouldForwardSummaryFilters() {
		// Given
		when(this.deckService.getSummaryPage(20, 0, 5L, 2L, DeckStatus.DRAFT, ACTOR))
			.thenReturn(DeckSummaryListResult.of(List.of(), 0));
		when(this.deckMapper.toDeckSummaryDTOs(List.of())).thenReturn(List.of());

		// When
		final ResponseEntity<DeckSummaryListResponseDTO> response =
			this.deckController.listDeckSummaries(null, null, 5, 2, "DRAFT");

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		verify(this.deckService).getSummaryPage(20, 0, 5L, 2L, DeckStatus.DRAFT, ACTOR);
	}

	@Test
	@DisplayName("Should reject an unknown status on summaries")
	void shouldRejectUnknownSummaryStatus() {
		assertThatThrownBy(() -> this.deckController.listDeckSummaries(null, null, null, null, "archived"))
			.isInstanceOf(InvalidDeckCompositionException.class)
			.hasMessageContaining("Invalid status");

		verify(this.deckService, never()).getSummaryPage(anyInt(), anyInt(), any(), any(), any(), any());
	}

	@Test
	@DisplayName("Should get deck by ID when it exists")
	void shouldGetDeckById_WhenExists() {
		// Given
		final DeckValidationResult validation = validation();
		when(this.deckService.findWithValidation(1L))
				.thenReturn(Optional.of(new DeckService.DeckWithValidation(this.testDeck, validation)));
		when(this.deckMapper.toCompleteDeckDTO(this.testDeck, validation, true))
				.thenReturn(this.testCompleteDeckDTO);

		// When
		final ResponseEntity<CompleteDeckDTO> response = this.deckController.getDeckById(1);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody()).isNotNull();
		assertThat(response.getBody().getId()).isEqualTo(1);
		assertThat(response.getBody().getDeck_name()).isEqualTo("Test Deck");
		verify(this.deckService).findWithValidation(1L);
	}

	@Test
	@DisplayName("Should let an admin read the review note of a foreign deck")
	void shouldGetForeignDeckAsAdmin() {
		// Given
		final Actor admin = new Actor(9L, "admin", true);
		final DeckValidationResult validation = validation();
		when(this.currentActorProvider.currentActorOrNull()).thenReturn(admin);
		when(this.deckService.findWithValidation(1L))
				.thenReturn(Optional.of(new DeckService.DeckWithValidation(this.testDeck, validation)));
		when(this.deckMapper.toCompleteDeckDTO(this.testDeck, validation, true))
				.thenReturn(this.testCompleteDeckDTO);

		// When
		final ResponseEntity<CompleteDeckDTO> response = this.deckController.getDeckById(1);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		verify(this.deckAccessPolicy).requireRead(this.testDeck, admin);
	}

	@Test
	@DisplayName("Should reject a pending deck with a note")
	void shouldRejectDeck() {
		// Given
		final Actor admin = new Actor(9L, "admin", true);
		final Deck pending = this.testDeck.toBuilder().status(DeckStatus.PENDING_REVIEW).build();
		final Deck rejected = this.testDeck.toBuilder().status(DeckStatus.DRAFT).build();
		final DeckDTO rejectedDTO = DeckDTO.builder().id(1).deck_name("Test Deck").user_id(1).format(1).build();
		final DeckReviewRequestDTO request = DeckReviewRequestDTO.builder()
				.decision(DeckReviewRequestDTO.Decision.REJECT)
				.note("Fix the mana base")
				.build();

		when(this.currentActorProvider.currentActorOrNull()).thenReturn(admin);
		when(this.deckService.findHeader(1L)).thenReturn(Optional.of(pending));
		when(this.deckService.reviewWithValidation(1L, DeckReviewDecision.REJECT, "Fix the mana base", 9L))
				.thenReturn(new DeckService.DeckWithValidation(rejected, validation()));
		when(this.deckMapper.toDeckDTO(eq(rejected), any(DeckValidationResult.class))).thenReturn(rejectedDTO);

		// When
		final ResponseEntity<DeckDTO> response = this.deckController.reviewDeck(1, request);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		verify(this.deckService).reviewWithValidation(1L, DeckReviewDecision.REJECT, "Fix the mana base", 9L);
	}

	@Test
	@DisplayName("Should clear a deck cover")
	void shouldClearDeckCover() {
		// Given
		final Deck updated = this.testDeck.toBuilder().coverCardId(null).build();
		final DeckDTO updatedDTO = DeckDTO.builder().id(1).deck_name("Test Deck").user_id(1).format(1).build();

		when(this.currentActorProvider.currentActorOrNull()).thenReturn(ACTOR);
		when(this.deckService.findHeader(1L)).thenReturn(Optional.of(this.testDeck));
		when(this.deckService.setCoverWithValidation(1L, null))
			.thenReturn(new DeckService.DeckWithValidation(updated, validation()));
		when(this.deckMapper.toDeckDTO(eq(updated), any(DeckValidationResult.class))).thenReturn(updatedDTO);

		// When
		final ResponseEntity<DeckDTO> response = this.deckController.setDeckCover(1, null);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		verify(this.deckService).setCoverWithValidation(1L, null);
	}

	@Test
	@DisplayName("Should move a deck to the root with a null request")
	void shouldMoveDeckToRootWithoutBody() {
		when(this.currentActorProvider.currentActorOrNull()).thenReturn(ACTOR);
		when(this.deckService.findHeader(1L)).thenReturn(Optional.of(this.testDeck));
		when(this.deckService.moveToFolderWithValidation(1L, null))
			.thenReturn(new DeckService.DeckWithValidation(this.testDeck, validation()));
		when(this.deckMapper.toDeckDTO(eq(this.testDeck), any(DeckValidationResult.class)))
			.thenReturn(DeckDTO.builder().id(1).deck_name("Test Deck").user_id(1).format(1).build());

		final var response = this.deckController.moveDeckToFolder(1, null);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		verify(this.deckService).moveToFolderWithValidation(1L, null);
	}

	@Test
	@DisplayName("Should move a deck to the root with an empty request")
	void shouldMoveDeckToRootWithEmptyBody() {
		final DeckFolderRequestDTO request = DeckFolderRequestDTO.builder().build();
		when(this.currentActorProvider.currentActorOrNull()).thenReturn(ACTOR);
		when(this.deckService.findHeader(1L)).thenReturn(Optional.of(this.testDeck));
		when(this.deckService.moveToFolderWithValidation(1L, null))
			.thenReturn(new DeckService.DeckWithValidation(this.testDeck, validation()));
		when(this.deckMapper.toDeckDTO(eq(this.testDeck), any(DeckValidationResult.class)))
			.thenReturn(DeckDTO.builder().id(1).deck_name("Test Deck").user_id(1).format(1).build());

		final var response = this.deckController.moveDeckToFolder(1, request);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		verify(this.deckService).moveToFolderWithValidation(1L, null);
	}

	@Test
	@DisplayName("Should read a deck anonymously without the review note")
	void shouldReadDeckAnonymously() {
		final DeckValidationResult validation = validation();
		when(this.currentActorProvider.currentActorOrNull()).thenReturn(null);
		when(this.deckService.findWithValidation(1L))
			.thenReturn(Optional.of(new DeckService.DeckWithValidation(this.testDeck, validation)));
		when(this.deckMapper.toCompleteDeckDTO(this.testDeck, validation, false))
			.thenReturn(this.testCompleteDeckDTO);

		final var response = this.deckController.getDeckById(1);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
	}

	@Test
	@DisplayName("Should set a deck cover with an explicit null card")
	void shouldSetDeckCoverWithNullCard() {
		final DeckCoverRequestDTO request = DeckCoverRequestDTO.builder().build();
		when(this.currentActorProvider.currentActorOrNull()).thenReturn(ACTOR);
		when(this.deckService.findHeader(1L)).thenReturn(Optional.of(this.testDeck));
		when(this.deckService.setCoverWithValidation(1L, null))
			.thenReturn(new DeckService.DeckWithValidation(this.testDeck, validation()));
		when(this.deckMapper.toDeckDTO(eq(this.testDeck), any(DeckValidationResult.class)))
			.thenReturn(DeckDTO.builder().id(1).deck_name("Test Deck").user_id(1).format(1).build());

		final var response = this.deckController.setDeckCover(1, request);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		verify(this.deckService).setCoverWithValidation(1L, null);
	}

	@Test
	@DisplayName("Should throw exception when deck not found by ID")
	void shouldReturn404_WhenDeckNotFound() {
		// When/Then
		assertThatThrownBy(() -> this.deckController.getDeckById(999)).isInstanceOf(DeckNotFoundException.class);

		verify(this.deckService).findWithValidation(999L);
	}

	@Test
	@DisplayName("Should create new deck and return 201")
	void shouldCreateDeck() {
		// Given
		final DeckDTO newDeckDTO = DeckDTO.builder().deck_name("New Deck").description("A new deck").user_id(1)
				.format(1).build();

		final Deck newDeck = this.testDeck.toBuilder().id(null).name("New Deck").build();
		final Deck createdDeck = this.testDeck.toBuilder().id(2L).name("New Deck").build();
		final DeckValidationResult validation = validation();

		final DeckDTO createdDeckDTO = DeckDTO.builder().id(2).deck_name("New Deck").description("A new deck")
				.user_id(1).format(1).creation_date(LocalDateTime.now())
				.last_modification(LocalDateTime.now()).build();

		when(this.deckMapper.toDeck(newDeckDTO)).thenReturn(newDeck);
		when(this.deckService.createWithValidation(any(Deck.class)))
			.thenReturn(new DeckService.DeckWithValidation(createdDeck, validation));
		when(this.deckMapper.toDeckDTO(createdDeck, validation)).thenReturn(createdDeckDTO);

		// When
		final ResponseEntity<DeckDTO> response = this.deckController.createDeck(newDeckDTO);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		assertThat(response.getBody()).isNotNull();
		assertThat(response.getBody().getId()).isEqualTo(2);
		assertThat(response.getBody().getDeck_name()).isEqualTo("New Deck");
		verify(this.deckService).createWithValidation(any(Deck.class));
		verify(this.deckService, never()).validate(anyLong());
	}

	@Test
	@DisplayName("Should duplicate a deck and return 201")
	void shouldDuplicateDeck() {
		// Given
		final Deck copy = this.testDeck.toBuilder().id(9L).name("Copy of Test Deck").userId(1L).build();
		final DeckDTO copyDTO = DeckDTO.builder().id(9).deck_name("Copy of Test Deck").user_id(1).format(1).build();
		final DeckValidationResult validation = validation();

		when(this.deckService.duplicateWithValidation(1L, null, 1L))
			.thenReturn(new DeckService.DeckWithValidation(copy, validation));
		when(this.deckMapper.toDeckDTO(copy, validation)).thenReturn(copyDTO);

		// When
		final ResponseEntity<DeckDTO> response = this.deckController.duplicateDeck(1, null);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		assertThat(response.getBody()).isNotNull();
		assertThat(response.getBody().getId()).isEqualTo(9);
		verify(this.deckAccessPolicy).requireRead(this.testDeck, ACTOR);
		verify(this.deckService).duplicateWithValidation(1L, null, 1L);
		verify(this.deckService, never()).validate(anyLong());
	}

	@Test
	@DisplayName("Should forward a custom name when duplicating a deck")
	void shouldDuplicateDeckWithCustomName() {
		// Given
		final Deck copy = this.testDeck.toBuilder().id(9L).name("My Copy").build();
		final DeckCopyRequestDTO request = DeckCopyRequestDTO.builder().deck_name("My Copy").build();
		final DeckValidationResult validation = validation();
		when(this.deckService.duplicateWithValidation(1L, "My Copy", 1L))
			.thenReturn(new DeckService.DeckWithValidation(copy, validation));
		when(this.deckMapper.toDeckDTO(copy, validation)).thenReturn(DeckDTO.builder().id(9).deck_name("My Copy")
				.user_id(1).format(1).build());

		// When
		this.deckController.duplicateDeck(1, request);

		// Then
		verify(this.deckService).duplicateWithValidation(1L, "My Copy", 1L);
	}

	@Test
	@DisplayName("Should return 404 when duplicating a missing deck")
	void shouldReturn404WhenDuplicatingMissingDeck() {
		// Given
		when(this.deckService.findHeader(999L)).thenReturn(Optional.empty());

		// When/Then
		assertThatThrownBy(() -> this.deckController.duplicateDeck(999, null))
				.isInstanceOf(DeckNotFoundException.class)
				.hasMessageContaining("Deck not found with id: 999");
		verify(this.deckService, never()).duplicateWithValidation(anyLong(), any(), anyLong());
	}

	@Test
	@DisplayName("Should update existing deck and return 200")
	void shouldUpdateDeck_WhenExists() {
		// Given
		final DeckDTO updatedDTO = DeckDTO.builder().id(1).deck_name("Updated Deck").description("Updated description")
				.user_id(1).format(1).build();

		final Deck updatedDeck = this.testDeck.toBuilder().name("Updated Deck").build();
		final Deck savedDeck = this.testDeck.toBuilder().name("Updated Deck").build();
		final DeckValidationResult validation = validation();

		final DeckDTO savedDTO = DeckDTO.builder().id(1).deck_name("Updated Deck").description("Updated description")
				.user_id(1).format(1).last_modification(LocalDateTime.now()).build();

		when(this.deckMapper.toDeck(updatedDTO)).thenReturn(updatedDeck);
		when(this.deckService.updateWithValidation(eq(1L), any(Deck.class)))
			.thenReturn(new DeckService.DeckWithValidation(savedDeck, validation));
		when(this.deckMapper.toDeckDTO(savedDeck, validation)).thenReturn(savedDTO);

		// When
		final ResponseEntity<DeckDTO> response = this.deckController.updateDeck(1, updatedDTO);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody()).isNotNull();
		assertThat(response.getBody().getDeck_name()).isEqualTo("Updated Deck");
		verify(this.deckService).updateWithValidation(eq(1L), any(Deck.class));
		verify(this.deckService, never()).validate(anyLong());
	}

	@Test
	@DisplayName("Should return the deck diagnosis")
	void shouldGetDeckValidation() {
		// Given
		final DeckValidationResult validation = DeckValidationResult.builder()
				.deckId(1L)
				.status(DeckStatus.DRAFT)
				.validationStatus(ValidationStatus.LEGAL)
				.issues(List.of())
				.build();
		final DeckValidationDTO dto = DeckValidationDTO.builder()
				.deck_id(1)
				.status(DeckValidationDTO.Status.DRAFT)
				.validation_status(DeckValidationDTO.Validation_status.LEGAL)
				.issues(List.of())
				.build();

		when(this.deckService.findWithValidation(1L))
				.thenReturn(Optional.of(new DeckService.DeckWithValidation(this.testDeck, validation)));
		when(this.deckValidationMapper.toDto(validation)).thenReturn(dto);

		// When
		final ResponseEntity<DeckValidationDTO> response = this.deckController.getDeckValidation(1);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody()).isNotNull();
		assertThat(response.getBody().getDeck_id()).isEqualTo(1);
		assertThat(response.getBody().getValidation_status()).isEqualTo(DeckValidationDTO.Validation_status.LEGAL);
		verify(this.deckService).findWithValidation(1L);
	}

	@Test
	@DisplayName("Should submit a deck for review")
	void shouldSubmitDeck() {
		// Given
		final Deck pending = this.testDeck.toBuilder().status(DeckStatus.PENDING_REVIEW).build();
		final DeckDTO pendingDTO = DeckDTO.builder().id(1).deck_name("Test Deck").user_id(1).format(1).build();

		when(this.currentActorProvider.currentActorOrNull()).thenReturn(ACTOR);
		when(this.deckService.findHeader(1L)).thenReturn(Optional.of(this.testDeck));
		when(this.deckService.submitForReviewWithValidation(1L))
			.thenReturn(new DeckService.DeckWithValidation(pending, validation()));
		when(this.deckMapper.toDeckDTO(eq(pending), any(DeckValidationResult.class))).thenReturn(pendingDTO);

		// When
		final ResponseEntity<DeckDTO> response = this.deckController.submitDeck(1);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody()).isNotNull();
		assertThat(response.getBody().getId()).isEqualTo(1);
		verify(this.deckAccessPolicy).requireWrite(this.testDeck, ACTOR);
		verify(this.deckService).submitForReviewWithValidation(1L);
		verify(this.deckService, never()).validate(anyLong());
	}

	@Test
	@DisplayName("Should approve a pending deck as an admin")
	void shouldReviewDeck() {
		// Given
		final Actor admin = new Actor(9L, "admin", true);
		final Deck pending = this.testDeck.toBuilder().status(DeckStatus.PENDING_REVIEW).build();
		final Deck published = this.testDeck.toBuilder().status(DeckStatus.PUBLISHED).build();
		final DeckDTO publishedDTO = DeckDTO.builder().id(1).deck_name("Test Deck").user_id(1).format(1).build();
		final DeckReviewRequestDTO request = DeckReviewRequestDTO.builder()
				.decision(DeckReviewRequestDTO.Decision.APPROVE)
				.note("Looks good")
				.build();

		when(this.currentActorProvider.currentActorOrNull()).thenReturn(admin);
		when(this.deckService.findHeader(1L)).thenReturn(Optional.of(pending));
		when(this.deckService.reviewWithValidation(1L, DeckReviewDecision.APPROVE, "Looks good", 9L))
			.thenReturn(new DeckService.DeckWithValidation(published, validation()));
		when(this.deckMapper.toDeckDTO(eq(published), any(DeckValidationResult.class))).thenReturn(publishedDTO);

		// When
		final ResponseEntity<DeckDTO> response = this.deckController.reviewDeck(1, request);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		verify(this.deckAccessPolicy).requireAdmin(admin);
		verify(this.deckService).reviewWithValidation(1L, DeckReviewDecision.APPROVE, "Looks good", 9L);
	}

	@Test
	@DisplayName("Should refuse an admin reviewing their own deck")
	void shouldRefuseSelfReview() {
		// Given
		final Actor admin = new Actor(1L, "admin", true);
		final Deck pending = this.testDeck.toBuilder().status(DeckStatus.PENDING_REVIEW).build();
		final DeckReviewRequestDTO request = DeckReviewRequestDTO.builder()
				.decision(DeckReviewRequestDTO.Decision.APPROVE)
				.build();

		when(this.currentActorProvider.currentActorOrNull()).thenReturn(admin);
		when(this.deckService.findHeader(1L)).thenReturn(Optional.of(pending));

		// When/Then
		assertThatThrownBy(() -> this.deckController.reviewDeck(1, request))
				.isInstanceOf(ForbiddenOperationException.class)
				.hasMessageContaining("own deck");
		verify(this.deckService, never()).reviewWithValidation(any(), any(), any(), any());
	}

	@Test
	@DisplayName("Should return a deck to draft")
	void shouldUnpublishDeck() {
		// Given
		final Deck draft = this.testDeck.toBuilder().status(DeckStatus.DRAFT).build();
		final DeckDTO draftDTO = DeckDTO.builder().id(1).deck_name("Test Deck").user_id(1).format(1).build();

		when(this.deckService.unpublishWithValidation(1L))
			.thenReturn(new DeckService.DeckWithValidation(draft, validation()));
		when(this.deckMapper.toDeckDTO(eq(draft), any(DeckValidationResult.class))).thenReturn(draftDTO);

		// When
		final ResponseEntity<DeckDTO> response = this.deckController.unpublishDeck(1);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody()).isNotNull();
		verify(this.deckService).unpublishWithValidation(1L);
		verify(this.deckService, never()).validate(anyLong());
	}

	@Test
	@DisplayName("Should add a card with its diagnosis")
	void shouldAddCardToDeck() {
		// Given
		final DeckCardRequestDTO request = DeckCardRequestDTO.builder()
				.card_id(100).quantity(4).section(DeckCardRequestDTO.Section.MAIN).build();
		final Deck updated = this.testDeck.toBuilder().status(DeckStatus.DRAFT).build();
		final DeckDTO dto = DeckDTO.builder().id(1).deck_name("Test Deck").user_id(1).format(1).build();

		when(this.deckService.addCardWithValidation(1L, 100L, 4, "main", null))
			.thenReturn(new DeckService.DeckWithValidation(updated, validation()));
		when(this.deckMapper.toDeckDTO(eq(updated), any(DeckValidationResult.class))).thenReturn(dto);

		// When
		final ResponseEntity<DeckDTO> response = this.deckController.addCardToDeck(1, request);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody()).isNotNull();
		verify(this.deckService).addCardWithValidation(1L, 100L, 4, "main", null);
		verify(this.deckService, never()).validate(anyLong());
	}

	@Test
	@DisplayName("Should default the card section to main")
	void shouldDefaultCardSectionToMain() {
		// Given
		final DeckCardRequestDTO request = DeckCardRequestDTO.builder().card_id(100).quantity(2).build();

		when(this.deckService.addCardWithValidation(1L, 100L, 2, "main", null))
			.thenReturn(new DeckService.DeckWithValidation(this.testDeck, validation()));
		when(this.deckMapper.toDeckDTO(eq(this.testDeck), any(DeckValidationResult.class)))
				.thenReturn(DeckDTO.builder().id(1).deck_name("Test Deck").user_id(1).format(1).build());

		// When
		this.deckController.addCardToDeck(1, request);

		// Then
		verify(this.deckService).addCardWithValidation(1L, 100L, 2, "main", null);
	}

	@Test
	@DisplayName("Should remove a card with its diagnosis")
	void shouldRemoveCardFromDeck() {
		// Given
		final Deck updated = this.testDeck.toBuilder().status(DeckStatus.DRAFT).build();
		final DeckDTO dto = DeckDTO.builder().id(1).deck_name("Test Deck").user_id(1).format(1).build();

		when(this.deckService.removeCardWithValidation(1L, 100L, 2, "sideboard", null))
			.thenReturn(new DeckService.DeckWithValidation(updated, validation()));
		when(this.deckMapper.toDeckDTO(eq(updated), any(DeckValidationResult.class))).thenReturn(dto);

		// When
		final ResponseEntity<DeckDTO> response = this.deckController.removeCardFromDeck(1, 100, 2, "sideboard", null);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		verify(this.deckService).removeCardWithValidation(1L, 100L, 2, "sideboard", null);
		verify(this.deckService, never()).validate(anyLong());
	}

	@Test
	@DisplayName("Should forward the card finish when adding")
	void shouldAddCardWithFinish() {
		// Given
		final DeckCardRequestDTO request = DeckCardRequestDTO.builder()
				.card_id(100).quantity(1).section(DeckCardRequestDTO.Section.MAIN)
				.finish(DeckCardRequestDTO.Finish.FOIL).build();
		final Deck updated = this.testDeck.toBuilder().status(DeckStatus.DRAFT).build();
		when(this.deckService.addCardWithValidation(1L, 100L, 1, "main", "foil"))
			.thenReturn(new DeckService.DeckWithValidation(updated, validation()));
		when(this.deckMapper.toDeckDTO(eq(updated), any(DeckValidationResult.class)))
				.thenReturn(DeckDTO.builder().id(1).deck_name("Test Deck").user_id(1).format(1).build());

		// When
		this.deckController.addCardToDeck(1, request);

		// Then
		verify(this.deckService).addCardWithValidation(1L, 100L, 1, "main", "foil");
	}

	@Test
	@DisplayName("Should forward the card finish when removing")
	void shouldRemoveCardWithFinish() {
		// Given
		when(this.deckService.removeCardWithValidation(1L, 100L, 1, "main", "etched"))
			.thenReturn(new DeckService.DeckWithValidation(this.testDeck, validation()));
		when(this.deckMapper.toDeckDTO(eq(this.testDeck), any(DeckValidationResult.class)))
				.thenReturn(DeckDTO.builder().id(1).deck_name("Test Deck").user_id(1).format(1).build());

		// When
		this.deckController.removeCardFromDeck(1, 100, 1, "main", "etched");

		// Then
		verify(this.deckService).removeCardWithValidation(1L, 100L, 1, "main", "etched");
	}

	@Test
	@DisplayName("Should default the removed card section to main")
	void shouldDefaultRemovedSectionToMain() {
		// Given
		when(this.deckService.removeCardWithValidation(eq(1L), eq(100L), eq(1), eq("main"), isNull()))
			.thenReturn(new DeckService.DeckWithValidation(this.testDeck, validation()));
		when(this.deckMapper.toDeckDTO(eq(this.testDeck), any(DeckValidationResult.class)))
				.thenReturn(DeckDTO.builder().id(1).deck_name("Test Deck").user_id(1).format(1).build());

		// When
		this.deckController.removeCardFromDeck(1, 100, 1, null, null);

		// Then
		verify(this.deckService).removeCardWithValidation(1L, 100L, 1, "main", null);
	}

	@Test
	@DisplayName("Should delete deck and return 204 when successful")
	void shouldDeleteDeck_WhenExists() {
		// Given
		when(this.deckService.deleteById(1L)).thenReturn(true);

		// When
		final ResponseEntity<Void> response = this.deckController.deleteDeck(1);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
		assertThat(response.getBody()).isNull();
		verify(this.deckService).deleteById(1L);
	}

	@Test
	@DisplayName("Should throw exception when deleting non-existent deck")
	void shouldReturn404_WhenDeletingNonExistentDeck() {
		// Given
		when(this.deckService.findHeader(999L)).thenReturn(Optional.empty());

		// When/Then
		assertThatThrownBy(() -> this.deckController.deleteDeck(999)).isInstanceOf(DeckNotFoundException.class)
				.hasMessageContaining("Deck not found with id: 999");

		verify(this.deckService, never()).deleteById(999L);
	}

	private static DeckValidationResult validation() {
		return DeckValidationResult.builder()
				.deckId(1L)
				.status(DeckStatus.DRAFT)
				.validationStatus(ValidationStatus.LEGAL)
				.issues(List.of())
				.build();
	}
}
