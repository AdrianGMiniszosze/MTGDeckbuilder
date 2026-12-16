package com.deckbuilder.mtgdeckbuilder.application;

import com.deckbuilder.mtgdeckbuilder.application.implement.CardTagServiceImpl;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CardRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CardTagRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.TagRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.CardNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.CardTagNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.DuplicateCardTagException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidCardTagException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.TagNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.mapper.CardTagEntityMapper;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardTagEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardTagId;
import com.deckbuilder.mtgdeckbuilder.model.CardTag;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("Card Tag Service Implementation Tests")
class CardTagServiceImplTest {

	@Mock
	private CardTagRepository cardTagRepository;

	@Mock
	private CardRepository cardRepository;

	@Mock
	private TagRepository tagRepository;

	@Mock
	private CardTagEntityMapper cardTagEntityMapper;

	@InjectMocks
	private CardTagServiceImpl cardTagService;

	@Test
	@DisplayName("Should reject a negative weight")
	void shouldRejectNegativeWeight() {
		when(this.cardRepository.existsById(1L)).thenReturn(true);
		when(this.tagRepository.existsById(2L)).thenReturn(true);

		assertThatThrownBy(() -> this.cardTagService.createCardTag(1L,
				CardTag.builder().tagId(2L).weight(-0.1).build()))
			.isInstanceOf(InvalidCardTagException.class).hasMessageContaining("weight must be zero or greater");
	}

	@Test
	@DisplayName("Should reject a confidence above one")
	void shouldRejectConfidenceAboveOne() {
		when(this.cardRepository.existsById(1L)).thenReturn(true);
		when(this.tagRepository.existsById(2L)).thenReturn(true);

		assertThatThrownBy(
				() -> this.cardTagService.createCardTag(1L, CardTag.builder().tagId(2L).confidence(1.1).build()))
			.isInstanceOf(InvalidCardTagException.class).hasMessageContaining("confidence must be between 0 and 1");
	}

	@Test
	@DisplayName("Should reject a negative confidence")
	void shouldRejectNegativeConfidence() {
		when(this.cardRepository.existsById(1L)).thenReturn(true);
		when(this.tagRepository.existsById(2L)).thenReturn(true);

		assertThatThrownBy(
				() -> this.cardTagService.createCardTag(1L, CardTag.builder().tagId(2L).confidence(-0.1).build()))
			.isInstanceOf(InvalidCardTagException.class).hasMessageContaining("confidence must be between 0 and 1");
	}

	@Test
	@DisplayName("Should reject listing tags of a missing card")
	void shouldRejectListingTagsOfMissingCard() {
		when(this.cardRepository.existsById(99L)).thenReturn(false);

		assertThatThrownBy(() -> this.cardTagService.findByCardId(99L))
			.isInstanceOf(CardNotFoundException.class);
	}

	@Test
	@DisplayName("Should reject creating a card tag without tag id")
	void shouldRejectCreateWithoutTagId() {
		when(this.cardRepository.existsById(1L)).thenReturn(true);

		assertThatThrownBy(() -> this.cardTagService.createCardTag(1L, CardTag.builder().weight(1.0).build()))
			.isInstanceOf(InvalidCardTagException.class).hasMessageContaining("tag_id is required");
	}

	@Test
	@DisplayName("Should reject an update without any field")
	void shouldRejectEmptyUpdate() {
		when(this.cardTagRepository.findById(new CardTagId(1L, 2L)))
			.thenReturn(Optional.of(new CardTagEntity()));

		assertThatThrownBy(() -> this.cardTagService.updateCardTag(1L, 2L, CardTag.builder().build()))
			.isInstanceOf(InvalidCardTagException.class).hasMessageContaining("weight or confidence");
	}

	@Test
	@DisplayName("Should update only confidence and keep weight")
	void shouldUpdateConfidenceOnly() {
		final CardTagEntity entity = new CardTagEntity();
		entity.setWeight(2.0);
		entity.setConfidence(0.5);
		when(this.cardTagRepository.findById(new CardTagId(1L, 2L))).thenReturn(Optional.of(entity));
		when(this.cardTagRepository.save(entity)).thenReturn(entity);
		when(this.cardTagEntityMapper.toModel(entity)).thenReturn(CardTag.builder().cardId(1L).tagId(2L)
			.weight(2.0).confidence(0.7).build());

		final CardTag updated = this.cardTagService.updateCardTag(1L, 2L,
				CardTag.builder().confidence(0.7).build());

		assertThat(updated.getWeight()).isEqualTo(2.0);
		assertThat(updated.getConfidence()).isEqualTo(0.7);
	}

}
