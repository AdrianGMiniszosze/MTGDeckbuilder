package com.deckbuilder.mtgdeckbuilder.application;

import com.deckbuilder.mtgdeckbuilder.application.implement.CollectionServiceImpl;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CardRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CollectionEntryRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CollectionEntryRepositoryCustom.CollectionQueryResult;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CollectionEntryRepositoryCustom.CollectionUpsertResult;
import com.deckbuilder.mtgdeckbuilder.infrastructure.SetRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.config.PaginationConfig;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.CardNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.CollectionEntryNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.CollectionQuantityLimitException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidCollectionDataException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.mapper.CollectionEntryEntityMapper;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CollectionEntryEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.SetEntity;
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

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("Collection Service Tests")
class CollectionServiceImplTest {

	@Mock
	private CollectionEntryRepository collectionEntryRepository;

	@Mock
	private CardRepository cardRepository;

	@Mock
	private SetRepository setRepository;

	@Mock
	private CollectionEntryEntityMapper entityMapper;

	private CollectionServiceImpl service;

	@BeforeEach
	void setUp() {
		this.service = new CollectionServiceImpl(this.collectionEntryRepository, this.cardRepository,
				this.setRepository, this.entityMapper, new PaginationConfig());
	}

	@Test
	@DisplayName("Should create a new entry and expose the card summary")
	void shouldCreateNewEntry() {
		final CollectionEntryEntity entity = entity(10L, 2);
		stubEnrichment(entity);
		when(this.cardRepository.existsById(5L)).thenReturn(true);
		when(this.collectionEntryRepository.upsert(1L, 5L, "foil", "mint", "en", 2, 9999))
			.thenReturn(new CollectionUpsertResult(10L, true));
		when(this.collectionEntryRepository.findById(10L)).thenReturn(Optional.of(entity));

		final CollectionEntryResult result = this.service.addEntry(1L, CollectionEntry.builder()
			.cardId(5L)
			.quantity(2)
			.finish("foil")
			.condition("mint")
			.language("en")
			.build());

		assertThat(result.created()).isTrue();
		assertThat(result.entry().getCardName()).isEqualTo("Lightning Bolt");
		assertThat(result.entry().getSetCode()).isEqualTo("DMU");
		assertThat(result.entry().getQuantity()).isEqualTo(2);
	}

	@Test
	@DisplayName("Should apply the identity defaults on add")
	void shouldApplyIdentityDefaults() {
		final CollectionEntryEntity entity = entity(10L, 1);
		stubEnrichment(entity);
		when(this.cardRepository.existsById(5L)).thenReturn(true);
		when(this.collectionEntryRepository.upsert(1L, 5L, "nonfoil", "near_mint", "en", 1, 9999))
			.thenReturn(new CollectionUpsertResult(10L, false));
		when(this.collectionEntryRepository.findById(10L)).thenReturn(Optional.of(entity));

		final CollectionEntryResult result = this.service.addEntry(1L,
				CollectionEntry.builder().cardId(5L).quantity(1).build());

		assertThat(result.created()).isFalse();
		verify(this.collectionEntryRepository).upsert(1L, 5L, "nonfoil", "near_mint", "en", 1, 9999);
	}

	@Test
	@DisplayName("Should reject an invalid add payload before touching the database")
	void shouldRejectInvalidAddPayload() {
		assertThatThrownBy(() -> this.service.addEntry(1L,
				CollectionEntry.builder().cardId(5L).quantity(0).build()))
			.isInstanceOf(InvalidCollectionDataException.class);

		assertThatThrownBy(() -> this.service.addEntry(1L, CollectionEntry.builder().quantity(1).build()))
			.isInstanceOf(InvalidCollectionDataException.class);

		verify(this.cardRepository, never()).existsById(anyLong());
	}

	@Test
	@DisplayName("Should reject an unknown finish, condition or language")
	void shouldRejectUnknownIdentity() {
		assertThatThrownBy(() -> this.service.addEntry(1L, CollectionEntry.builder()
			.cardId(5L).quantity(1).finish("shiny").build()))
			.isInstanceOf(InvalidCollectionDataException.class);

		assertThatThrownBy(() -> this.service.addEntry(1L, CollectionEntry.builder()
			.cardId(5L).quantity(1).condition("perfect").build()))
			.isInstanceOf(InvalidCollectionDataException.class);

		assertThatThrownBy(() -> this.service.addEntry(1L, CollectionEntry.builder()
			.cardId(5L).quantity(1).language("ENGLISH").build()))
			.isInstanceOf(InvalidCollectionDataException.class);
	}

	@Test
	@DisplayName("Should reject an unknown card")
	void shouldRejectUnknownCard() {
		when(this.cardRepository.existsById(5L)).thenReturn(false);

		assertThatThrownBy(() -> this.service.addEntry(1L,
				CollectionEntry.builder().cardId(5L).quantity(1).build()))
			.isInstanceOf(CardNotFoundException.class);
	}

	@Test
	@DisplayName("Should translate a skipped upsert into the quantity limit error")
	void shouldRejectQuantityLimit() {
		when(this.cardRepository.existsById(5L)).thenReturn(true);
		when(this.collectionEntryRepository.upsert(1L, 5L, "nonfoil", "near_mint", "en", 1, 9999))
			.thenReturn(new CollectionUpsertResult(null, false));

		assertThatThrownBy(() -> this.service.addEntry(1L,
				CollectionEntry.builder().cardId(5L).quantity(1).build()))
			.isInstanceOf(CollectionQuantityLimitException.class);
	}

	@Test
	@DisplayName("Should list the caller's page with totals and stable defaults")
	void shouldListCollection() {
		final CollectionEntryEntity entity = entity(10L, 2);
		stubEnrichment(entity);
		when(this.collectionEntryRepository.search(any(), eq(0), eq(20)))
			.thenReturn(new CollectionQueryResult(List.of(entity), 1, 2));
		final CollectionSearchCriteria criteria = CollectionSearchCriteria.builder().userId(1L).build();

		final CollectionListResult result = this.service.getCollection(criteria, 20, 0);

		assertThat(result.getTotalEntries()).isEqualTo(1);
		assertThat(result.getTotalCards()).isEqualTo(2);
		assertThat(result.getEntries()).hasSize(1);
		assertThat(result.getEntries().getFirst().getCardName()).isEqualTo("Lightning Bolt");
		final ArgumentCaptor<CollectionSearchCriteria> captor = ArgumentCaptor
			.forClass(CollectionSearchCriteria.class);
		verify(this.collectionEntryRepository).search(captor.capture(), eq(0), eq(20));
		assertThat(captor.getValue().getSort()).isEqualTo("name");
		assertThat(captor.getValue().getDirection()).isEqualTo("asc");
	}

	@Test
	@DisplayName("Should reject invalid filters and sorting")
	void shouldRejectInvalidFilters() {
		assertThatThrownBy(() -> this.service.getCollection(
				CollectionSearchCriteria.builder().userId(1L).sort("price").build(), 20, 0))
			.isInstanceOf(InvalidCollectionDataException.class);

		assertThatThrownBy(() -> this.service.getCollection(
				CollectionSearchCriteria.builder().userId(1L).direction("sideways").build(), 20, 0))
			.isInstanceOf(InvalidCollectionDataException.class);

		assertThatThrownBy(() -> this.service.getCollection(
				CollectionSearchCriteria.builder().userId(1L).finish("shiny").build(), 20, 0))
			.isInstanceOf(InvalidCollectionDataException.class);

		assertThatThrownBy(() -> this.service.getCollection(
				CollectionSearchCriteria.builder().userId(1L).condition("perfect").build(), 20, 0))
			.isInstanceOf(InvalidCollectionDataException.class);

		assertThatThrownBy(() -> this.service.getCollection(
				CollectionSearchCriteria.builder().userId(1L).language("english").build(), 20, 0))
			.isInstanceOf(InvalidCollectionDataException.class);

		assertThatThrownBy(() -> this.service.getCollection(
				CollectionSearchCriteria.builder().userId(1L).rarity("shiny").build(), 20, 0))
			.isInstanceOf(InvalidCollectionDataException.class);

		assertThatThrownBy(() -> this.service.getCollection(
				CollectionSearchCriteria.builder().userId(1L).set("nope").build(), 20, 0))
			.isInstanceOf(InvalidCollectionDataException.class);

		verify(this.collectionEntryRepository, never()).search(any(), anyInt(), anyInt());
	}

	@Test
	@DisplayName("Should return an empty page without querying cards")
	void shouldReturnEmptyPage() {
		when(this.collectionEntryRepository.search(any(), eq(0), eq(20)))
			.thenReturn(new CollectionQueryResult(List.of(), 0, 0));

		final CollectionListResult result = this.service.getCollection(
				CollectionSearchCriteria.builder().userId(1L).build(), 20, 0);

		assertThat(result.getEntries()).isEmpty();
		assertThat(result.getTotalEntries()).isZero();
		assertThat(result.getTotalCards()).isZero();
		verify(this.cardRepository, never()).findAllById(any());
	}

	@Test
	@DisplayName("Should update only the quantity of the caller's entry")
	void shouldUpdateQuantity() {
		final CollectionEntryEntity entity = entity(10L, 2);
		stubEnrichment(entity);
		when(this.collectionEntryRepository.findByIdAndUserId(10L, 1L)).thenReturn(Optional.of(entity));
		when(this.collectionEntryRepository.saveAndFlush(entity)).thenReturn(entity);

		final CollectionEntry result = this.service.updateQuantity(1L, 10L, 7);

		assertThat(entity.getQuantity()).isEqualTo(7);
		assertThat(result.getQuantity()).isEqualTo(7);
	}

	@Test
	@DisplayName("Should hide another user's entry on update")
	void shouldHideForeignEntryOnUpdate() {
		when(this.collectionEntryRepository.findByIdAndUserId(10L, 1L)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> this.service.updateQuantity(1L, 10L, 7))
			.isInstanceOf(CollectionEntryNotFoundException.class);
	}

	@Test
	@DisplayName("Should reject an invalid update quantity")
	void shouldRejectInvalidUpdateQuantity() {
		assertThatThrownBy(() -> this.service.updateQuantity(1L, 10L, 0))
			.isInstanceOf(InvalidCollectionDataException.class);
		assertThatThrownBy(() -> this.service.updateQuantity(1L, 10L, 10_000))
			.isInstanceOf(InvalidCollectionDataException.class);
		assertThatThrownBy(() -> this.service.updateQuantity(1L, 10L, null))
			.isInstanceOf(InvalidCollectionDataException.class);
	}

	@Test
	@DisplayName("Should delete the caller's entry")
	void shouldDeleteEntry() {
		final CollectionEntryEntity entity = entity(10L, 2);
		when(this.collectionEntryRepository.findByIdAndUserId(10L, 1L)).thenReturn(Optional.of(entity));

		this.service.deleteEntry(1L, 10L);

		verify(this.collectionEntryRepository).delete(entity);
	}

	@Test
	@DisplayName("Should hide another user's entry on delete")
	void shouldHideForeignEntryOnDelete() {
		when(this.collectionEntryRepository.findByIdAndUserId(10L, 1L)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> this.service.deleteEntry(1L, 10L))
			.isInstanceOf(CollectionEntryNotFoundException.class);
		verify(this.collectionEntryRepository, never()).delete(any());
	}

	@Test
	@DisplayName("Should cap the query offset when the page overflows an int")
	void shouldCapOverflowingOffset() {
		when(this.collectionEntryRepository.search(any(), eq(Integer.MAX_VALUE), eq(100)))
			.thenReturn(new CollectionQueryResult(List.of(), 0, 0));

		this.service.getCollection(CollectionSearchCriteria.builder().userId(1L).build(), 100, Integer.MAX_VALUE);

		verify(this.collectionEntryRepository).search(any(), eq(Integer.MAX_VALUE), eq(100));
	}

	@Test
	@DisplayName("Should reject a null entry and a missing quantity")
	void shouldRejectNullEntryAndMissingQuantity() {
		assertThatThrownBy(() -> this.service.addEntry(1L, null))
			.isInstanceOf(InvalidCollectionDataException.class);

		assertThatThrownBy(() -> this.service.addEntry(1L, CollectionEntry.builder().cardId(5L).build()))
			.isInstanceOf(InvalidCollectionDataException.class);
	}

	@Test
	@DisplayName("Should fail when the upsert row disappears before read-back")
	void shouldFailWhenUpsertRowDisappears() {
		when(this.cardRepository.existsById(5L)).thenReturn(true);
		when(this.collectionEntryRepository.upsert(1L, 5L, "nonfoil", "near_mint", "en", 1, 9999))
			.thenReturn(new CollectionUpsertResult(10L, true));
		when(this.collectionEntryRepository.findById(10L)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> this.service.addEntry(1L,
				CollectionEntry.builder().cardId(5L).quantity(1).build()))
			.isInstanceOf(CollectionEntryNotFoundException.class);
	}

	@Test
	@DisplayName("Should apply defaults to blank identity fields")
	void shouldDefaultBlankIdentity() {
		final CollectionEntryEntity entity = entity(10L, 1);
		stubEnrichment(entity);
		when(this.cardRepository.existsById(5L)).thenReturn(true);
		when(this.collectionEntryRepository.upsert(1L, 5L, "nonfoil", "near_mint", "en", 1, 9999))
			.thenReturn(new CollectionUpsertResult(10L, true));
		when(this.collectionEntryRepository.findById(10L)).thenReturn(Optional.of(entity));

		this.service.addEntry(1L, CollectionEntry.builder()
			.cardId(5L)
			.quantity(1)
			.finish(" ")
			.condition(" ")
			.language(" ")
			.build());

		verify(this.collectionEntryRepository).upsert(1L, 5L, "nonfoil", "near_mint", "en", 1, 9999);
	}

	@Test
	@DisplayName("Should ignore blank filters")
	void shouldIgnoreBlankFilters() {
		when(this.collectionEntryRepository.search(any(), eq(0), eq(20)))
			.thenReturn(new CollectionQueryResult(List.of(), 0, 0));

		this.service.getCollection(CollectionSearchCriteria.builder()
			.userId(1L)
			.search(" ")
			.finish(" ")
			.condition(" ")
			.language(" ")
			.build(), 20, 0);

		verify(this.collectionEntryRepository).search(any(), eq(0), eq(20));
	}

	@Test
	@DisplayName("Should tolerate a printing without a set")
	void shouldEnrichWithoutSet() {
		final CollectionEntryEntity entity = entity(10L, 1);
		stubEnrichment(entity);
		final CardEntity card = card();
		card.setCardSetId(null);
		when(this.cardRepository.findAllById(any())).thenReturn(List.of(card));
		when(this.collectionEntryRepository.findByIdAndUserId(10L, 1L)).thenReturn(Optional.of(entity));
		when(this.collectionEntryRepository.saveAndFlush(entity)).thenReturn(entity);

		final CollectionEntry result = this.service.updateQuantity(1L, 10L, 3);

		assertThat(result.getCardName()).isEqualTo("Lightning Bolt");
		assertThat(result.getCardSetId()).isNull();
		assertThat(result.getSetCode()).isNull();
		verify(this.setRepository, never()).findAllById(any());
	}

	@Test
	@DisplayName("Should keep the row when the set is missing")
	void shouldEnrichWhenSetIsMissing() {
		final CollectionEntryEntity entity = entity(10L, 1);
		stubEnrichment(entity);
		when(this.setRepository.findAllById(any())).thenReturn(List.of());
		when(this.collectionEntryRepository.findByIdAndUserId(10L, 1L)).thenReturn(Optional.of(entity));
		when(this.collectionEntryRepository.saveAndFlush(entity)).thenReturn(entity);

		final CollectionEntry result = this.service.updateQuantity(1L, 10L, 3);

		assertThat(result.getCardName()).isEqualTo("Lightning Bolt");
		assertThat(result.getSetName()).isNull();
		assertThat(result.getSetCode()).isNull();
	}

	@Test
	@DisplayName("Should keep the row when the printing is missing")
	void shouldEnrichWhenCardIsMissing() {
		final CollectionEntryEntity entity = entity(10L, 1);
		stubEnrichment(entity);
		when(this.cardRepository.findAllById(any())).thenReturn(List.of());
		when(this.collectionEntryRepository.findByIdAndUserId(10L, 1L)).thenReturn(Optional.of(entity));
		when(this.collectionEntryRepository.saveAndFlush(entity)).thenReturn(entity);

		final CollectionEntry result = this.service.updateQuantity(1L, 10L, 3);

		assertThat(result.getCardName()).isNull();
		verify(this.setRepository, never()).findAllById(any());
	}

	private void stubEnrichment(CollectionEntryEntity entity) {
		when(this.entityMapper.toModel(any(CollectionEntryEntity.class))).thenAnswer(invocation -> {
			final CollectionEntryEntity source = invocation.getArgument(0);
			return CollectionEntry.builder()
				.id(source.getId())
				.userId(source.getUserId())
				.cardId(source.getCardId())
				.finish(source.getFinish())
				.condition(source.getCondition())
				.language(source.getLanguage())
				.quantity(source.getQuantity())
				.createdAt(source.getCreatedAt())
				.updatedAt(source.getUpdatedAt())
				.build();
		});
		when(this.cardRepository.findAllById(any())).thenReturn(List.of(card()));
		when(this.setRepository.findAllById(any())).thenReturn(List.of(set()));
	}

	private static CollectionEntryEntity entity(Long id, int quantity) {
		final CollectionEntryEntity entity = new CollectionEntryEntity();
		entity.setId(id);
		entity.setUserId(1L);
		entity.setCardId(5L);
		entity.setFinish("nonfoil");
		entity.setCondition("near_mint");
		entity.setLanguage("en");
		entity.setQuantity(quantity);
		entity.setCreatedAt(LocalDateTime.now());
		entity.setUpdatedAt(LocalDateTime.now());
		return entity;
	}

	private static CardEntity card() {
		final CardEntity card = new CardEntity();
		card.setId(5L);
		card.setName("Lightning Bolt");
		card.setRarity("rare");
		card.setImageUrl("https://example.com/bolt.jpg");
		card.setManaCost("{R}");
		card.setCmc(1);
		card.setTypeLine("Instant");
		card.setCollectorNumber("001");
		card.setCardSetId(7L);
		return card;
	}

	private static SetEntity set() {
		final SetEntity set = new SetEntity();
		set.setId(7L);
		set.setName("Dominaria United");
		set.setCode("DMU");
		return set;
	}
}
