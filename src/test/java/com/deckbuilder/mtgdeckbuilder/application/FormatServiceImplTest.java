package com.deckbuilder.mtgdeckbuilder.application;

import com.deckbuilder.mtgdeckbuilder.application.implement.FormatServiceImpl;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CardLegalityRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.FormatRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.FormatNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.mapper.FormatEntityMapper;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardLegalityEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.FormatEntity;
import com.deckbuilder.mtgdeckbuilder.model.Card;
import com.deckbuilder.mtgdeckbuilder.model.CardSearchCriteria;
import com.deckbuilder.mtgdeckbuilder.model.CardSearchResult;
import com.deckbuilder.mtgdeckbuilder.model.Format;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Format Service Implementation Tests")
class FormatServiceImplTest {

	@Mock
	private FormatRepository formatRepository;

	@Mock
	private FormatEntityMapper formatEntityMapper;

	@Mock
	private CardService cardService;

	@Mock
	private CardLegalityRepository cardLegalityRepository;

	@InjectMocks
	private FormatServiceImpl formatService;

	private Format testFormat;
	private FormatEntity testFormatEntity;

	@BeforeEach
	void setUp() {
		this.testFormat = Format.builder().id(1L).name("Standard").description("Standard format").minDeckSize(60)
				.maxDeckSize(60).maxSideboardSize(15).maxCopies(4).singleton(false).requiresCommander(false).build();

		this.testFormatEntity = new FormatEntity();
		this.testFormatEntity.setId(1L);
		this.testFormatEntity.setName("Standard");
		this.testFormatEntity.setDescription("Standard format");
		this.testFormatEntity.setMinDeckSize(60);
		this.testFormatEntity.setMaxDeckSize(60);
		this.testFormatEntity.setMaxSideboardSize(15);
		this.testFormatEntity.setMaxCopies(4);
		this.testFormatEntity.setSingleton(false);
		this.testFormatEntity.setRequiresCommander(false);
	}

	@Test
	@DisplayName("Should get all formats")
	void shouldGetAllFormats() {
		// Given
		final Format format2 = this.testFormat.toBuilder().id(2L).name("Commander").build();
		final FormatEntity entity2 = new FormatEntity();
		entity2.setId(2L);
		entity2.setName("Commander");

		when(this.formatRepository.findAll()).thenReturn(Arrays.asList(this.testFormatEntity, entity2));
		when(this.formatEntityMapper.toModelList(anyList())).thenReturn(Arrays.asList(this.testFormat, format2));

		// When
		final List<Format> result = this.formatService.getAll();

		// Then
		assertThat(result).hasSize(2);
		assertThat(result.get(0).getName()).isEqualTo("Standard");
		assertThat(result.get(1).getName()).isEqualTo("Commander");
		verify(this.formatRepository).findAll();
	}

	@Test
	@DisplayName("Should map a format found by id")
	void shouldFindFormatByIdentity() {
		// Given
		when(this.formatRepository.findById(1L)).thenReturn(Optional.of(this.testFormatEntity));
		when(this.formatEntityMapper.toModel(this.testFormatEntity)).thenReturn(this.testFormat);

		// When / Then
		assertThat(this.formatService.findById(1L)).contains(this.testFormat);

		// Given
		when(this.formatRepository.findById(999L)).thenReturn(Optional.empty());

		// When / Then
		assertThat(this.formatService.findById(999L)).isEmpty();
	}

	@Test
	@DisplayName("Should create new format")
	void shouldCreateFormat() {
		// Given
		final Format newFormat = this.testFormat.toBuilder().id(null).build();
		when(this.formatEntityMapper.toEntity(any(Format.class))).thenReturn(this.testFormatEntity);
		when(this.formatRepository.save(any(FormatEntity.class))).thenReturn(this.testFormatEntity);
		when(this.formatEntityMapper.toModel(this.testFormatEntity)).thenReturn(this.testFormat);

		// When
		final Format result = this.formatService.create(newFormat);

		// Then
		assertThat(result).isNotNull();
		assertThat(result.getName()).isEqualTo("Standard");
		verify(this.formatRepository).save(any(FormatEntity.class));
	}

	@Test
	@DisplayName("Should update existing format")
	void shouldUpdateFormat_WhenExists() {
		// Given
		final Format updatedFormat = this.testFormat.toBuilder().description("Updated description").build();
		when(this.formatRepository.findById(1L)).thenReturn(Optional.of(this.testFormatEntity));
		when(this.formatRepository.save(any(FormatEntity.class))).thenReturn(this.testFormatEntity);
		when(this.formatEntityMapper.toModel(this.testFormatEntity)).thenReturn(updatedFormat);

		// When
		final Format result = this.formatService.update(1L, updatedFormat);

		// Then
		assertThat(result).isNotNull();
		assertThat(result.getDescription()).isEqualTo("Updated description");
		verify(this.formatRepository).findById(1L);
		verify(this.formatEntityMapper).updateEntity(updatedFormat, this.testFormatEntity);
		verify(this.formatRepository).save(this.testFormatEntity);
	}

	@Test
	@DisplayName("Should throw exception when updating non-existent format")
	void shouldThrowException_WhenUpdatingNonExistentFormat() {
		// Given
		when(this.formatRepository.findById(999L)).thenReturn(Optional.empty());

		// When/Then
		assertThatThrownBy(() -> this.formatService.update(999L, this.testFormat))
				.isInstanceOf(FormatNotFoundException.class).hasMessageContaining("Format not found with id: 999");

		verify(this.formatRepository).findById(999L);
		verify(this.formatRepository, never()).save(any());
	}

	@Test
	@DisplayName("Should delete format by ID when it exists")
	void shouldDeleteFormat_WhenExists() {
		// Given
		when(this.formatRepository.existsById(1L)).thenReturn(true);
		doNothing().when(this.formatRepository).deleteById(1L);

		// When
		final boolean result = this.formatService.deleteById(1L);

		// Then
		assertThat(result).isTrue();
		verify(this.formatRepository).existsById(1L);
		verify(this.formatRepository).deleteById(1L);
	}

	@Test
	@DisplayName("Should return false when deleting non-existent format")
	void shouldReturnFalse_WhenDeletingNonExistentFormat() {
		// Given
		when(this.formatRepository.existsById(999L)).thenReturn(false);

		// When
		final boolean result = this.formatService.deleteById(999L);

		// Then
		assertThat(result).isFalse();
		verify(this.formatRepository).existsById(999L);
		verify(this.formatRepository, never()).deleteById(any());
	}

	@Test
	@DisplayName("Should search cards for an existing format through the card service")
	void shouldSearchCardsByFormat() {
		// Given
		final CardSearchResult result = CardSearchResult.of(List.of(), 0);
		when(this.formatRepository.existsById(1L)).thenReturn(true);
		when(this.cardService.searchCardsWithCriteria(any(CardSearchCriteria.class), eq(10), eq(0)))
			.thenReturn(result);

		// When
		final CardSearchResult found = this.formatService.searchCardsByFormatId(1L, 10, 0);

		// Then
		assertThat(found).isSameAs(result);
	}

	@Test
	@DisplayName("Should reject an unknown format when searching cards")
	void shouldRejectUnknownFormatWhenSearchingCards() {
		when(this.formatRepository.existsById(999L)).thenReturn(false);

		assertThatThrownBy(() -> this.formatService.searchCardsByFormatId(999L, 10, 0))
			.isInstanceOf(FormatNotFoundException.class);
	}

}
