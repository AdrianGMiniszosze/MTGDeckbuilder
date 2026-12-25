package com.deckbuilder.mtgdeckbuilder.contract;

import com.deckbuilder.apigenerator.openapi.api.model.DeckDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CompleteDeckDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckListResponseDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckSummaryDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckSummaryListResponseDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckCardRequestDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckCardMoveRequestDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckCardQuantityRequestDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckCopyRequestDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckImportRequestDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckImportResponseDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckImportUrlRequestDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckShareLinkCreatedDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckShareLinkListResponseDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckShareLinkRequestDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckCompanionRequestDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckCoverRequestDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckFolderRequestDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckReviewRequestDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckValidationDTO;
import com.deckbuilder.mtgdeckbuilder.application.DeckImportService;
import com.deckbuilder.mtgdeckbuilder.application.DeckService;
import com.deckbuilder.mtgdeckbuilder.application.DeckShareLinkService;
import com.deckbuilder.mtgdeckbuilder.application.DeckUrlImportService;
import com.deckbuilder.mtgdeckbuilder.application.implement.DeckAccessPolicy;
import com.deckbuilder.mtgdeckbuilder.contract.mapper.DeckImportMapper;
import com.deckbuilder.mtgdeckbuilder.contract.mapper.DeckMapper;
import com.deckbuilder.mtgdeckbuilder.contract.mapper.DeckValidationMapper;
import com.deckbuilder.mtgdeckbuilder.contract.mapper.ShareLinkMapper;
import com.deckbuilder.mtgdeckbuilder.infrastructure.config.PaginationConfig;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.DeckNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.ForbiddenOperationException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidDeckCompositionException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.CurrentActorProvider;
import com.deckbuilder.mtgdeckbuilder.model.Actor;
import com.deckbuilder.mtgdeckbuilder.model.CreatedShareLink;
import com.deckbuilder.mtgdeckbuilder.model.Deck;
import com.deckbuilder.mtgdeckbuilder.model.DeckImportMode;
import com.deckbuilder.mtgdeckbuilder.model.DeckImportResult;
import com.deckbuilder.mtgdeckbuilder.model.DeckListResult;
import com.deckbuilder.mtgdeckbuilder.model.DeckShareLink;
import com.deckbuilder.mtgdeckbuilder.model.DeckReviewDecision;
import com.deckbuilder.mtgdeckbuilder.model.DeckStatus;
import com.deckbuilder.mtgdeckbuilder.model.DeckSummary;
import com.deckbuilder.mtgdeckbuilder.model.DeckSummaryListResult;
import com.deckbuilder.mtgdeckbuilder.model.DeckValidationResult;
import com.deckbuilder.mtgdeckbuilder.model.ValidationStatus;
import org.junit.jupiter.api.AfterEach;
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
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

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
	private DeckImportService deckImportService;

	@Mock
	private DeckUrlImportService deckUrlImportService;

	@Mock
	private DeckShareLinkService deckShareLinkService;

	@Mock
	private DeckMapper deckMapper;

	@Mock
	private DeckImportMapper deckImportMapper;

	@Mock
	private DeckValidationMapper deckValidationMapper;

	@Mock
	private ShareLinkMapper shareLinkMapper;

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
		this.testDeck = Deck.builder().id(1L).name("Test Deck").description("A test deck").userId(1L).formatId(1L)
				.isPrivate(false).created(LocalDateTime.now()).modified(LocalDateTime.now()).build();

        this.testCompleteDeckDTO = CompleteDeckDTO.builder().id(1).deck_name("Test Deck").description("A test deck").user_id(1)
				.format(1).creation_date(LocalDateTime.now())
				.last_modification(LocalDateTime.now()).build();
	}

	@AfterEach
	void clearRequestAttributes() {
		RequestContextHolder.resetRequestAttributes();
	}

	@Test
	@DisplayName("Should list all decks with default pagination")
	void shouldListAllDecks_WithDefaultPagination() {
		// Given
		when(this.currentActorProvider.currentActorOrNull()).thenReturn(ACTOR);
		final Deck deck2 = this.testDeck.toBuilder().id(2L).name("Deck 2").build();
		final CompleteDeckDTO deckDTO2 = CompleteDeckDTO.builder().id(2).deck_name("Deck 2").user_id(1).format(1)
				.build();

		when(this.deckService.getAllPage(20, 0, null, null, null, ACTOR))
				.thenReturn(DeckListResult.of(Arrays.asList(this.testDeck, deck2), 2));
		when(this.deckMapper.toCompleteDecksDTO(anyList())).thenReturn(Arrays.asList(this.testCompleteDeckDTO, deckDTO2));

		// When
		final ResponseEntity<DeckListResponseDTO> response = this.deckController.listDecks(null, null, null, null,
				null, null, null, null);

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
		when(this.currentActorProvider.currentActorOrNull()).thenReturn(ACTOR);
		when(this.deckService.getAllPage(20, 1, null, null, null, ACTOR))
				.thenReturn(DeckListResult.of(Collections.singletonList(this.testDeck), 1));
		when(this.deckMapper.toCompleteDecksDTO(anyList())).thenReturn(Collections.singletonList(this.testCompleteDeckDTO));

		// When
		final ResponseEntity<DeckListResponseDTO> response = this.deckController.listDecks(20, 1, null, null, null,
				null, null, null);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody().getDecks()).hasSize(1);
		verify(this.deckService).getAllPage(20, 1, null, null, null, ACTOR);
	}

	@Test
	@DisplayName("Should filter decks by pending review status")
	void shouldFilterPendingReviewDecks() {
		// Given
		when(this.currentActorProvider.currentActorOrNull()).thenReturn(ACTOR);
		when(this.deckService.getAllPage(20, 0, null, null, DeckStatus.PENDING_REVIEW, ACTOR))
			.thenReturn(DeckListResult.of(Collections.singletonList(this.testDeck), 1));
		when(this.deckMapper.toCompleteDecksDTO(anyList()))
			.thenReturn(Collections.singletonList(this.testCompleteDeckDTO));

		// When
		final ResponseEntity<DeckListResponseDTO> response = this.deckController.listDecks(null, null, null, null,
				"pending_review", null, null, null);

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
		when(this.deckService.setCoverWithValidation(1L, 100L, null))
			.thenReturn(new DeckService.DeckWithValidation(updated, validation()));
		when(this.deckMapper.toDeckDTO(eq(updated), any(DeckValidationResult.class))).thenReturn(updatedDTO);

		// When
		final ResponseEntity<DeckDTO> response = this.deckController.setDeckCover(1, request);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		verify(this.deckAccessPolicy).requireWrite(this.testDeck, ACTOR);
		verify(this.deckService).setCoverWithValidation(1L, 100L, null);
	}

	@Test
	@DisplayName("Should set a deck companion and clear it with null")
	void shouldSetAndClearDeckCompanion() {
		final Deck updated = this.testDeck.toBuilder().companionCardId(100L).build();
		final DeckDTO updatedDTO = DeckDTO.builder().id(1).deck_name("Test Deck").user_id(1).format(1).build();
		final DeckCompanionRequestDTO request = DeckCompanionRequestDTO.builder().card_id(100).build();

		when(this.currentActorProvider.currentActorOrNull()).thenReturn(ACTOR);
		when(this.deckService.findHeader(1L)).thenReturn(Optional.of(this.testDeck));
		when(this.deckService.setCompanionWithValidation(1L, 100L, null))
			.thenReturn(new DeckService.DeckWithValidation(updated, validation()));
		when(this.deckMapper.toDeckDTO(eq(updated), any(DeckValidationResult.class))).thenReturn(updatedDTO);

		final ResponseEntity<DeckDTO> response = this.deckController.setDeckCompanion(1, request);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		verify(this.deckAccessPolicy).requireWrite(this.testDeck, ACTOR);
		verify(this.deckService).setCompanionWithValidation(1L, 100L, null);

		final Deck cleared = this.testDeck.toBuilder().companionCardId(null).build();
		when(this.deckService.setCompanionWithValidation(1L, null, null))
			.thenReturn(new DeckService.DeckWithValidation(cleared, validation()));
		when(this.deckMapper.toDeckDTO(eq(cleared), any(DeckValidationResult.class))).thenReturn(updatedDTO);

		final ResponseEntity<DeckDTO> clearedResponse = this.deckController
			.setDeckCompanion(1, DeckCompanionRequestDTO.builder().build());
		assertThat(clearedResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
		verify(this.deckService).setCompanionWithValidation(1L, null, null);

		this.deckController.setDeckCompanion(1, null);
		verify(this.deckService, times(2)).setCompanionWithValidation(1L, null, null);
	}

	@Test
	@DisplayName("Should accept the draft status filter case-insensitively")
	void shouldAcceptDraftStatusFilter() {
		// Given
		when(this.currentActorProvider.currentActorOrNull()).thenReturn(ACTOR);
		when(this.deckService.getAllPage(20, 0, null, null, DeckStatus.DRAFT, ACTOR))
			.thenReturn(DeckListResult.of(Collections.singletonList(this.testDeck), 1));
		when(this.deckMapper.toCompleteDecksDTO(anyList())).thenReturn(Collections.singletonList(this.testCompleteDeckDTO));

		// When
		final ResponseEntity<DeckListResponseDTO> response = this.deckController.listDecks(null, null, null, null,
				"DRAFT", null, null, null);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		verify(this.deckService).getAllPage(20, 0, null, null, DeckStatus.DRAFT, ACTOR);
	}

	@Test
	@DisplayName("Should reject an unknown status on summaries")
	void shouldRejectUnknownSummaryStatus() {
		assertThatThrownBy(() -> this.deckController.listDeckSummaries(null, null, null, null, "archived", null,
				null, null, null))
			.isInstanceOf(InvalidDeckCompositionException.class)
			.hasMessageContaining("Invalid status");

		verify(this.deckService, never()).getSummaryPage(anyInt(), anyInt(), any(), any(), any(), any());
	}

	@Test
	@DisplayName("Should forward deck name and validation filters to the service")
	void shouldForwardDeckValidationFilters() {
		when(this.currentActorProvider.currentActorOrNull()).thenReturn(ACTOR);
		when(this.deckService.getAllPage(20, 0, 1L, 2L, null, "Alpha", true, ValidationStatus.ILLEGAL, ACTOR))
			.thenReturn(DeckListResult.of(List.of(this.testDeck), 1));
		when(this.deckMapper.toCompleteDecksDTO(anyList()))
			.thenReturn(List.of(this.testCompleteDeckDTO));

		final ResponseEntity<DeckListResponseDTO> response = this.deckController.listDecks(null, null, 1, 2,
				null, "Alpha", true, "ILLEGAL");

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		verify(this.deckService).getAllPage(20, 0, 1L, 2L, null, "Alpha", true, ValidationStatus.ILLEGAL, ACTOR);

		when(this.deckService.getAllPage(20, 0, null, null, null, null, false, null, ACTOR))
			.thenReturn(DeckListResult.of(List.of(), 0));
		when(this.deckMapper.toCompleteDecksDTO(anyList())).thenReturn(List.of());
		this.deckController.listDecks(null, null, null, null, null, null, false, null);
		verify(this.deckService).getAllPage(20, 0, null, null, null, null, false, null, ACTOR);
	}

	@Test
	@DisplayName("Should forward include_validation to summaries")
	void shouldForwardIncludeValidationToSummaries() {
		when(this.currentActorProvider.currentActorOrNull()).thenReturn(ACTOR);
		when(this.deckService.getSummaryPage(20, 0, 1L, 2L, null, null, null, null, true, ACTOR))
			.thenReturn(DeckSummaryListResult.of(List.of(DeckSummary.builder().id(1L).deckName("Alpha").build()), 1));
		when(this.deckMapper.toDeckSummaryDTOs(anyList()))
			.thenReturn(List.of(DeckSummaryDTO.builder().id(1).deck_name("Alpha").user_id(1).format(1)
				.main_count(0).sideboard_count(0).maybeboard_count(0).build()));

		final ResponseEntity<DeckSummaryListResponseDTO> response = this.deckController.listDeckSummaries(null, null,
				1, 2, null, null, null, null, true);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		verify(this.deckService).getSummaryPage(20, 0, 1L, 2L, null, null, null, null, true, ACTOR);
	}

	@Test
	@DisplayName("Should forward name-only summary filters and blank names with validation filters")
	void shouldForwardNameOnlyAndBlankNameFilters() {
		when(this.currentActorProvider.currentActorOrNull()).thenReturn(ACTOR);
		when(this.deckService.getSummaryPage(20, 0, null, null, null, "Alpha", null, null, false, ACTOR))
			.thenReturn(DeckSummaryListResult.of(List.of(), 0));
		when(this.deckMapper.toDeckSummaryDTOs(anyList())).thenReturn(List.of());

		this.deckController.listDeckSummaries(null, null, null, null, null, "Alpha", null, null, null);
		verify(this.deckService).getSummaryPage(20, 0, null, null, null, "Alpha", null, null, false, ACTOR);

		when(this.deckService.getSummaryPage(20, 0, null, null, null, "   ", null, ValidationStatus.UNKNOWN,
				false, ACTOR)).thenReturn(DeckSummaryListResult.of(List.of(), 0));
		this.deckController.listDeckSummaries(null, null, null, null, null, "   ", null, "unknown", null);
		verify(this.deckService).getSummaryPage(20, 0, null, null, null, "   ", null, ValidationStatus.UNKNOWN,
				false, ACTOR);

		when(this.deckService.getAllPage(20, 0, null, null, null, "   ", null, ValidationStatus.UNKNOWN, ACTOR))
			.thenReturn(DeckListResult.of(List.of(), 0));
		when(this.deckMapper.toCompleteDecksDTO(anyList())).thenReturn(List.of());
		this.deckController.listDecks(null, null, null, null, null, "   ", null, "unknown");
		verify(this.deckService).getAllPage(20, 0, null, null, null, "   ", null, ValidationStatus.UNKNOWN, ACTOR);
	}

	@Test
	@DisplayName("Should reject an unknown validation status")
	void shouldRejectUnknownValidationStatus() {
		assertThatThrownBy(() -> this.deckController.listDeckSummaries(null, null, null, null, null, null, null,
				"maybe", null))
			.isInstanceOf(InvalidDeckCompositionException.class)
			.hasMessageContaining("Invalid validation_status");

		verifyNoInteractions(this.deckService);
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
	@DisplayName("Should clear a deck cover")
	void shouldClearDeckCover() {
		// Given
		final Deck updated = this.testDeck.toBuilder().coverCardId(null).build();
		final DeckDTO updatedDTO = DeckDTO.builder().id(1).deck_name("Test Deck").user_id(1).format(1).build();

		when(this.currentActorProvider.currentActorOrNull()).thenReturn(ACTOR);
		when(this.deckService.findHeader(1L)).thenReturn(Optional.of(this.testDeck));
		when(this.deckService.setCoverWithValidation(1L, null, null))
			.thenReturn(new DeckService.DeckWithValidation(updated, validation()));
		when(this.deckMapper.toDeckDTO(eq(updated), any(DeckValidationResult.class))).thenReturn(updatedDTO);

		// When
		final ResponseEntity<DeckDTO> response = this.deckController.setDeckCover(1, null);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		verify(this.deckService).setCoverWithValidation(1L, null, null);
	}

	@Test
	@DisplayName("Should move a deck to the root with a null request")
	void shouldMoveDeckToRootWithoutBody() {
		when(this.currentActorProvider.currentActorOrNull()).thenReturn(ACTOR);
		when(this.deckService.findHeader(1L)).thenReturn(Optional.of(this.testDeck));
		when(this.deckService.moveToFolderWithValidation(1L, null, null))
			.thenReturn(new DeckService.DeckWithValidation(this.testDeck, validation()));
		when(this.deckMapper.toDeckDTO(eq(this.testDeck), any(DeckValidationResult.class)))
			.thenReturn(DeckDTO.builder().id(1).deck_name("Test Deck").user_id(1).format(1).build());

		final var response = this.deckController.moveDeckToFolder(1, null);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		verify(this.deckService).moveToFolderWithValidation(1L, null, null);
	}

	@Test
	@DisplayName("Should move a deck to the root with an empty request")
	void shouldMoveDeckToRootWithEmptyBody() {
		final DeckFolderRequestDTO request = DeckFolderRequestDTO.builder().build();
		when(this.currentActorProvider.currentActorOrNull()).thenReturn(ACTOR);
		when(this.deckService.findHeader(1L)).thenReturn(Optional.of(this.testDeck));
		when(this.deckService.moveToFolderWithValidation(1L, null, null))
			.thenReturn(new DeckService.DeckWithValidation(this.testDeck, validation()));
		when(this.deckMapper.toDeckDTO(eq(this.testDeck), any(DeckValidationResult.class)))
			.thenReturn(DeckDTO.builder().id(1).deck_name("Test Deck").user_id(1).format(1).build());

		final var response = this.deckController.moveDeckToFolder(1, request);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		verify(this.deckService).moveToFolderWithValidation(1L, null, null);
	}

	@Test
	@DisplayName("Should set a deck cover with an explicit null card")
	void shouldSetDeckCoverWithNullCard() {
		final DeckCoverRequestDTO request = DeckCoverRequestDTO.builder().build();
		when(this.currentActorProvider.currentActorOrNull()).thenReturn(ACTOR);
		when(this.deckService.findHeader(1L)).thenReturn(Optional.of(this.testDeck));
		when(this.deckService.setCoverWithValidation(1L, null, null))
			.thenReturn(new DeckService.DeckWithValidation(this.testDeck, validation()));
		when(this.deckMapper.toDeckDTO(eq(this.testDeck), any(DeckValidationResult.class)))
			.thenReturn(DeckDTO.builder().id(1).deck_name("Test Deck").user_id(1).format(1).build());

		final var response = this.deckController.setDeckCover(1, request);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		verify(this.deckService).setCoverWithValidation(1L, null, null);
	}

	@Test
	@DisplayName("Should throw exception when deck not found by ID")
	void shouldReturn404_WhenDeckNotFound() {
		// When/Then
		assertThatThrownBy(() -> this.deckController.getDeckById(999)).isInstanceOf(DeckNotFoundException.class);

		verify(this.deckService).findWithValidation(999L);
	}

	@Test
	@DisplayName("Should duplicate a deck and return 201")
	void shouldDuplicateDeck() {
		// Given
		when(this.currentActorProvider.requireActor()).thenReturn(ACTOR);
		when(this.deckService.findHeader(1L)).thenReturn(Optional.of(this.testDeck));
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
		when(this.currentActorProvider.requireActor()).thenReturn(ACTOR);
		when(this.deckService.findHeader(1L)).thenReturn(Optional.of(this.testDeck));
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
		when(this.currentActorProvider.requireActor()).thenReturn(ACTOR);
		when(this.deckService.findHeader(999L)).thenReturn(Optional.empty());

		// When/Then
		assertThatThrownBy(() -> this.deckController.duplicateDeck(999, null))
				.isInstanceOf(DeckNotFoundException.class)
				.hasMessageContaining("Deck not found with id: 999");
		verify(this.deckService, never()).duplicateWithValidation(anyLong(), any(), anyLong());
	}

	@Test
	@DisplayName("Should create, list and revoke deck share links with no-store responses")
	void shouldManageDeckShareLinks() {
		when(this.currentActorProvider.requireActor()).thenReturn(ACTOR);
		when(this.deckService.findHeader(1L)).thenReturn(Optional.of(this.testDeck));
		final DeckShareLink link = DeckShareLink.builder().id(2L).deckId(1L).active(true).build();
		final CreatedShareLink created = new CreatedShareLink(link, "tok", "https://share/tok");
		final DeckShareLinkCreatedDTO createdDTO = DeckShareLinkCreatedDTO.builder().id(2).token("tok")
			.url("https://share/tok").created_at(LocalDateTime.now()).expires_at(LocalDateTime.now().plusDays(1))
			.build();
		when(this.deckShareLinkService.create(1L, null, ACTOR)).thenReturn(created);
		when(this.deckShareLinkService.create(1L, 7, ACTOR)).thenReturn(created);
		when(this.shareLinkMapper.toCreatedDto(created)).thenReturn(createdDTO);
		final DeckShareLinkListResponseDTO listDTO = DeckShareLinkListResponseDTO.builder().links(List.of()).build();
		when(this.deckShareLinkService.list(1L)).thenReturn(List.of(link));
		when(this.shareLinkMapper.toListDto(List.of(link))).thenReturn(listDTO);

		final ResponseEntity<DeckShareLinkCreatedDTO> first = this.deckController.createDeckShareLink(1, null);
		assertThat(first.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		assertThat(first.getHeaders().getCacheControl()).isEqualTo("no-store");
		assertThat(first.getBody()).isSameAs(createdDTO);
		this.deckController.createDeckShareLink(1,
				DeckShareLinkRequestDTO.builder().expires_in_days(7).build());
		verify(this.deckShareLinkService).create(1L, 7, ACTOR);

		final ResponseEntity<DeckShareLinkListResponseDTO> listed =
			this.deckController.listDeckShareLinks(1);
		assertThat(listed.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(listed.getHeaders().getCacheControl()).isEqualTo("no-store");
		assertThat(listed.getBody()).isSameAs(listDTO);

		final ResponseEntity<Void> revoked = this.deckController.revokeDeckShareLink(1, 2);
		assertThat(revoked.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
		assertThat(revoked.getHeaders().getCacheControl()).isEqualTo("no-store");
		verify(this.deckShareLinkService).revoke(1L, 2L, ACTOR);
		verify(this.deckAccessPolicy, times(4)).requireWrite(this.testDeck, ACTOR);
	}

	@Test
	@DisplayName("Should import from URL for preview and applied modes")
	void shouldImportDeckFromUrl() {
		when(this.currentActorProvider.requireActor()).thenReturn(ACTOR);
		when(this.deckService.findHeader(1L)).thenReturn(Optional.of(this.testDeck));
		final DeckImportUrlRequestDTO preview = DeckImportUrlRequestDTO.builder()
			.url("https://archidekt.com/decks/1/").mode(DeckImportUrlRequestDTO.Mode.MERGE).dry_run(true).build();
		final DeckImportResult previewResult = DeckImportResult.builder().dryRun(true).issues(List.of()).build();
		final DeckImportResponseDTO basePreview = DeckImportResponseDTO.builder().dry_run(true)
			.summary(com.deckbuilder.apigenerator.openapi.api.model.DeckImportSummaryDTO.builder()
				.lines(1).resolved(1).unresolved(0).ignored(0).build())
			.issues(List.of()).build();
		when(this.deckUrlImportService.importFromUrl(1L, "https://archidekt.com/decks/1/", DeckImportMode.MERGE,
				true, null)).thenReturn(previewResult);
		when(this.deckImportMapper.toResponse(previewResult)).thenReturn(basePreview);

		final ResponseEntity<DeckImportResponseDTO> previewResponse =
			this.deckController.importDeckFromUrl(1, preview);
		assertThat(previewResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(previewResponse.getBody().getDry_run()).isTrue();
		assertThat(previewResponse.getBody().getDeck()).isNull();

		final DeckImportUrlRequestDTO applied = DeckImportUrlRequestDTO.builder()
			.url("https://archidekt.com/decks/1/").mode(DeckImportUrlRequestDTO.Mode.REPLACE).dry_run(false).build();
		final DeckImportResult appliedResult = DeckImportResult.builder().dryRun(false).issues(List.of())
			.deck(this.testDeck).validation(validation()).build();
		final DeckImportResponseDTO baseApplied = DeckImportResponseDTO.builder().dry_run(false)
			.summary(com.deckbuilder.apigenerator.openapi.api.model.DeckImportSummaryDTO.builder()
				.lines(1).resolved(1).unresolved(0).ignored(0).build())
			.issues(List.of()).build();
		when(this.deckUrlImportService.importFromUrl(1L, "https://archidekt.com/decks/1/", DeckImportMode.REPLACE,
				false, null)).thenReturn(appliedResult);
		when(this.deckImportMapper.toResponse(appliedResult)).thenReturn(baseApplied);
		when(this.deckMapper.toCompleteDeckDTO(this.testDeck, appliedResult.getValidation(), true))
			.thenReturn(this.testCompleteDeckDTO);

		final ResponseEntity<DeckImportResponseDTO> appliedResponse =
			this.deckController.importDeckFromUrl(1, applied);
		assertThat(appliedResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(appliedResponse.getBody().getDeck()).isSameAs(this.testCompleteDeckDTO);
		assertThat(appliedResponse.getBody().getSummary().getLines()).isEqualTo(1);

		final DeckImportRequestDTO textRequest = DeckImportRequestDTO.builder().text("1 Bolt")
			.mode(DeckImportRequestDTO.Mode.MERGE).build();
		when(this.deckImportService.importDeck(1L, DeckImportMode.MERGE, "1 Bolt", false, null))
			.thenReturn(previewResult);
		this.deckController.importDeck(1, textRequest);
		verify(this.deckImportService).importDeck(1L, DeckImportMode.MERGE, "1 Bolt", false, null);
		verify(this.deckAccessPolicy, times(3)).requireWrite(this.testDeck, ACTOR);
	}

	@Test
	@DisplayName("Should parse raw, quoted, weak and wildcard If-Match headers")
	void shouldParseIfMatchHeaders() {
		assertThat(DeckController.parseExpectedVersion(null)).isNull();
		assertThat(DeckController.parseExpectedVersion("   ")).isNull();
		assertThat(DeckController.parseExpectedVersion("*")).isNull();
		assertThat(DeckController.parseExpectedVersion("3")).isEqualTo(3L);
		assertThat(DeckController.parseExpectedVersion("\"3\"")).isEqualTo(3L);
		assertThat(DeckController.parseExpectedVersion("W/\"3\"")).isEqualTo(3L);
		for (final String invalid : List.of("abc", "0", "-1", "\"3")) {
			assertThatThrownBy(() -> DeckController.parseExpectedVersion(invalid))
				.isInstanceOf(InvalidDeckCompositionException.class)
				.hasMessageContaining("If-Match");
		}
	}

	@Test
	@DisplayName("Should forward the If-Match request header to the service")
	void shouldForwardIfMatchHeader() {
		final MockHttpServletRequest request = new MockHttpServletRequest();
		request.addHeader("If-Match", "\"4\"");
		RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
		final Deck updated = this.testDeck.toBuilder().coverCardId(100L).build();
		final DeckDTO updatedDTO = DeckDTO.builder().id(1).deck_name("Test Deck").user_id(1).format(1).build();
		when(this.currentActorProvider.currentActorOrNull()).thenReturn(ACTOR);
		when(this.deckService.findHeader(1L)).thenReturn(Optional.of(this.testDeck));
		when(this.deckService.setCoverWithValidation(1L, 100L, 4L))
			.thenReturn(new DeckService.DeckWithValidation(updated, validation()));
		when(this.deckMapper.toDeckDTO(eq(updated), any(DeckValidationResult.class))).thenReturn(updatedDTO);

		final ResponseEntity<DeckDTO> response = this.deckController.setDeckCover(1,
				DeckCoverRequestDTO.builder().card_id(100).build());

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		verify(this.deckService).setCoverWithValidation(1L, 100L, 4L);
	}

	@Test
	@DisplayName("Should forward card moves and absolute quantities to the service")
	void shouldMoveCardsAndSetAbsoluteQuantity() {
		when(this.currentActorProvider.currentActorOrNull()).thenReturn(ACTOR);
		when(this.deckService.findHeader(1L)).thenReturn(Optional.of(this.testDeck));
		when(this.deckMapper.toDeckDTO(eq(this.testDeck), any(DeckValidationResult.class)))
			.thenReturn(DeckDTO.builder().id(1).deck_name("Test Deck").user_id(1).format(1).build());
		when(this.deckService.moveCardWithValidation(1L, 100L, "main", "foil", "sideboard", "etched", 2, null))
			.thenReturn(new DeckService.DeckWithValidation(this.testDeck, validation()));
		when(this.deckService.moveCardWithValidation(1L, 100L, "main", null, "sideboard", null, null, null))
			.thenReturn(new DeckService.DeckWithValidation(this.testDeck, validation()));

		final DeckCardMoveRequestDTO move = DeckCardMoveRequestDTO.builder()
			.card_id(100)
			.from_section(DeckCardMoveRequestDTO.From_section.MAIN)
			.from_finish(DeckCardMoveRequestDTO.From_finish.FOIL)
			.to_section(DeckCardMoveRequestDTO.To_section.SIDEBOARD)
			.to_finish(DeckCardMoveRequestDTO.To_finish.ETCHED)
			.quantity(2)
			.build();
		assertThat(this.deckController.moveCardInDeck(1, move).getStatusCode()).isEqualTo(HttpStatus.OK);

		final DeckCardMoveRequestDTO defaults = DeckCardMoveRequestDTO.builder()
			.card_id(100)
			.from_section(DeckCardMoveRequestDTO.From_section.MAIN)
			.to_section(DeckCardMoveRequestDTO.To_section.SIDEBOARD)
			.build();
		assertThat(this.deckController.moveCardInDeck(1, defaults).getStatusCode()).isEqualTo(HttpStatus.OK);
		verify(this.deckService).moveCardWithValidation(1L, 100L, "main", "foil", "sideboard", "etched", 2, null);
		verify(this.deckService).moveCardWithValidation(1L, 100L, "main", null, "sideboard", null, null, null);

		when(this.deckService.setCardQuantityWithValidation(1L, 100L, 3, "main", null, null))
			.thenReturn(new DeckService.DeckWithValidation(this.testDeck, validation()));
		when(this.deckService.setCardQuantityWithValidation(1L, 100L, 2, "sideboard", "foil", null))
			.thenReturn(new DeckService.DeckWithValidation(this.testDeck, validation()));
		final DeckCardQuantityRequestDTO quantity = DeckCardQuantityRequestDTO.builder().quantity(3).build();
		assertThat(this.deckController.setCardQuantity(1, 100, null, null, quantity).getStatusCode())
			.isEqualTo(HttpStatus.OK);
		final DeckCardQuantityRequestDTO secondQuantity = DeckCardQuantityRequestDTO.builder().quantity(2).build();
		assertThat(this.deckController.setCardQuantity(1, 100, "sideboard", "foil", secondQuantity).getStatusCode())
			.isEqualTo(HttpStatus.OK);
		verify(this.deckService).setCardQuantityWithValidation(1L, 100L, 3, "main", null, null);
		verify(this.deckService).setCardQuantityWithValidation(1L, 100L, 2, "sideboard", "foil", null);
	}

	@Test
	@DisplayName("Should default the card section to main")
	void shouldDefaultCardSectionToMain() {
		// Given
		when(this.currentActorProvider.currentActorOrNull()).thenReturn(ACTOR);
		when(this.deckService.findHeader(1L)).thenReturn(Optional.of(this.testDeck));
		final DeckCardRequestDTO request = DeckCardRequestDTO.builder().card_id(100).quantity(2).build();

		when(this.deckService.addCardWithValidation(1L, 100L, 2, "main", null, null))
			.thenReturn(new DeckService.DeckWithValidation(this.testDeck, validation()));
		when(this.deckMapper.toDeckDTO(eq(this.testDeck), any(DeckValidationResult.class)))
				.thenReturn(DeckDTO.builder().id(1).deck_name("Test Deck").user_id(1).format(1).build());

		// When
		this.deckController.addCardToDeck(1, request);

		// Then
		verify(this.deckService).addCardWithValidation(1L, 100L, 2, "main", null, null);
	}

	@Test
	@DisplayName("Should default the removed card section to main")
	void shouldDefaultRemovedSectionToMain() {
		// Given
		when(this.currentActorProvider.currentActorOrNull()).thenReturn(ACTOR);
		when(this.deckService.findHeader(1L)).thenReturn(Optional.of(this.testDeck));
		when(this.deckService.removeCardWithValidation(1L, 100L, 1, "main", null, null))
			.thenReturn(new DeckService.DeckWithValidation(this.testDeck, validation()));
		when(this.deckMapper.toDeckDTO(eq(this.testDeck), any(DeckValidationResult.class)))
				.thenReturn(DeckDTO.builder().id(1).deck_name("Test Deck").user_id(1).format(1).build());

		// When
		this.deckController.removeCardFromDeck(1, 100, 1, null, null);

		// Then
		verify(this.deckService).removeCardWithValidation(1L, 100L, 1, "main", null, null);
	}

	@Test
	@DisplayName("Should reject a missing remove quantity before service call")
	void shouldRejectMissingRemoveQuantity() {
		when(this.currentActorProvider.currentActorOrNull()).thenReturn(ACTOR);
		when(this.deckService.findHeader(1L)).thenReturn(Optional.of(this.testDeck));

		assertThatThrownBy(() -> this.deckController.removeCardFromDeck(1, 100, null, null, null))
				.isInstanceOf(InvalidDeckCompositionException.class);

		verify(this.deckService, never()).removeCardWithValidation(anyLong(), anyLong(), anyInt(), any(), any(),
				any());
	}

	@Test
	@DisplayName("Should delete deck and return 204 when successful")
	void shouldDeleteDeck_WhenExists() {
		// Given
		when(this.currentActorProvider.currentActorOrNull()).thenReturn(ACTOR);
		when(this.deckService.findHeader(1L)).thenReturn(Optional.of(this.testDeck));
		when(this.deckService.deleteById(1L, null)).thenReturn(true);

		// When
		final ResponseEntity<Void> response = this.deckController.deleteDeck(1);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
		assertThat(response.getBody()).isNull();
		verify(this.deckService).deleteById(1L, null);
	}

	@Test
	@DisplayName("Should throw exception when deleting non-existent deck")
	void shouldReturn404_WhenDeletingNonExistentDeck() {
		// Given
		when(this.deckService.findHeader(999L)).thenReturn(Optional.empty());

		// When/Then
		assertThatThrownBy(() -> this.deckController.deleteDeck(999)).isInstanceOf(DeckNotFoundException.class)
				.hasMessageContaining("Deck not found with id: 999");

		verify(this.deckService, never()).deleteById(999L, null);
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
