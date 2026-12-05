package com.deckbuilder.mtgdeckbuilder.contract;

import com.deckbuilder.apigenerator.openapi.api.model.CollectionEntryDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CollectionEntryRequestDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CollectionListResponseDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CollectionQuantityUpdateDTO;
import com.deckbuilder.mtgdeckbuilder.application.CollectionService;
import com.deckbuilder.mtgdeckbuilder.contract.mapper.CollectionMapper;
import com.deckbuilder.mtgdeckbuilder.infrastructure.config.PaginationConfig;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.CurrentActorProvider;
import com.deckbuilder.mtgdeckbuilder.model.Actor;
import com.deckbuilder.mtgdeckbuilder.model.CollectionEntry;
import com.deckbuilder.mtgdeckbuilder.model.CollectionEntryResult;
import com.deckbuilder.mtgdeckbuilder.model.CollectionListResult;
import com.deckbuilder.mtgdeckbuilder.model.CollectionSearchCriteria;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("Collection Controller Tests")
class CollectionControllerTest {

	@Mock
	private CollectionService collectionService;

	@Mock
	private CollectionMapper collectionMapper;

	@Mock
	private CurrentActorProvider currentActorProvider;

	private CollectionController controller;

	@BeforeEach
	void setUp() {
		this.controller = new CollectionController(this.collectionService, this.collectionMapper,
				this.currentActorProvider, new PaginationConfig());
		when(this.currentActorProvider.requireActor()).thenReturn(new Actor(1L, "owner", false));
	}

	@Test
	@DisplayName("Should list the caller's collection with no-store")
	void shouldListCollection() {
		final CollectionEntry entry = entry();
		final CollectionEntryDTO dto = dto();
		when(this.collectionService.getCollection(any(), eq(20), eq(0)))
			.thenReturn(CollectionListResult.of(List.of(entry), 1, 4));
		when(this.collectionMapper.toDtoList(List.of(entry))).thenReturn(List.of(dto));

		final ResponseEntity<CollectionListResponseDTO> response = this.controller.listCollection(20, 0, "bolt",
				"DMU", "rare", "foil", "mint", "en", "name", "asc");

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
		assertThat(response.getBody()).isNotNull();
		assertThat(response.getBody().getTotal_entries()).isEqualTo(1);
		assertThat(response.getBody().getTotal_cards()).isEqualTo(4);
		assertThat(response.getBody().getCollection()).containsExactly(dto);

		final ArgumentCaptor<CollectionSearchCriteria> captor = ArgumentCaptor
			.forClass(CollectionSearchCriteria.class);
		verify(this.collectionService).getCollection(captor.capture(), eq(20), eq(0));
		assertThat(captor.getValue().getUserId()).isEqualTo(1L);
		assertThat(captor.getValue().getSearch()).isEqualTo("bolt");
		assertThat(captor.getValue().getSet()).isEqualTo("DMU");
	}

	@Test
	@DisplayName("Should answer 201 when the entry is new")
	void shouldAnswerCreatedForNewEntry() {
		final CollectionEntryRequestDTO request = CollectionEntryRequestDTO.builder()
			.card_id(5).quantity(2).finish(CollectionEntryRequestDTO.Finish.FOIL).build();
		final CollectionEntry input = entry();
		final CollectionEntry saved = entry();
		final CollectionEntryDTO dto = dto();
		when(this.collectionMapper.toModel(request)).thenReturn(input);
		when(this.collectionService.addEntry(1L, input)).thenReturn(new CollectionEntryResult(saved, true));
		when(this.collectionMapper.toDto(saved)).thenReturn(dto);

		final ResponseEntity<CollectionEntryDTO> response = this.controller.addCollectionEntry(request);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
		assertThat(response.getBody()).isEqualTo(dto);
	}

	@Test
	@DisplayName("Should answer 200 when the entry is merged")
	void shouldAnswerOkForMergedEntry() {
		final CollectionEntryRequestDTO request = CollectionEntryRequestDTO.builder().card_id(5).quantity(2).build();
		final CollectionEntry input = entry();
		final CollectionEntry saved = entry();
		when(this.collectionMapper.toModel(request)).thenReturn(input);
		when(this.collectionService.addEntry(1L, input)).thenReturn(new CollectionEntryResult(saved, false));
		when(this.collectionMapper.toDto(saved)).thenReturn(dto());

		final ResponseEntity<CollectionEntryDTO> response = this.controller.addCollectionEntry(request);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
	}

	@Test
	@DisplayName("Should update the quantity with no-store")
	void shouldUpdateQuantity() {
		final CollectionQuantityUpdateDTO request = CollectionQuantityUpdateDTO.builder().quantity(9).build();
		final CollectionEntry saved = entry();
		when(this.collectionService.updateQuantity(1L, 10L, 9)).thenReturn(saved);
		when(this.collectionMapper.toDto(saved)).thenReturn(dto());

		final ResponseEntity<CollectionEntryDTO> response = this.controller.updateCollectionEntry(10, request);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
	}

	@Test
	@DisplayName("Should delete the entry with 204 and no-store")
	void shouldDeleteEntry() {
		final ResponseEntity<Void> response = this.controller.deleteCollectionEntry(10);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
		assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
		verify(this.collectionService).deleteEntry(1L, 10L);
	}

	private static CollectionEntry entry() {
		return CollectionEntry.builder()
			.id(10L)
			.userId(1L)
			.cardId(5L)
			.cardName("Lightning Bolt")
			.rarity("rare")
			.finish("nonfoil")
			.condition("near_mint")
			.language("en")
			.quantity(2)
			.updatedAt(LocalDateTime.now())
			.build();
	}

	private static CollectionEntryDTO dto() {
		return CollectionEntryDTO.builder()
			.id(10)
			.card_id(5)
			.card_name("Lightning Bolt")
			.rarity(CollectionEntryDTO.Rarity.RARE)
			.finish(CollectionEntryDTO.Finish.NONFOIL)
			.condition(CollectionEntryDTO.Condition.NEAR_MINT)
			.language("en")
			.quantity(2)
			.updated_at(LocalDateTime.now())
			.build();
	}
}
