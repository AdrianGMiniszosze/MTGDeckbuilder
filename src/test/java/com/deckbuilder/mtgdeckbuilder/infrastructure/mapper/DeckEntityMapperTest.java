package com.deckbuilder.mtgdeckbuilder.infrastructure.mapper;

import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckEntity;
import com.deckbuilder.mtgdeckbuilder.model.Deck;
import com.deckbuilder.mtgdeckbuilder.model.DeckStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import java.time.LocalDateTime;
import java.util.ArrayList;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Deck Entity Mapper Tests")
class DeckEntityMapperTest {

	private final DeckEntityMapper mapper = Mappers.getMapper(DeckEntityMapper.class);

	@Test
	@DisplayName("Should preserve server-managed fields when updating a managed deck")
	void shouldPreserveServerManagedFieldsOnUpdate() {
		final LocalDateTime created = LocalDateTime.of(2026, 1, 1, 10, 0);
		final LocalDateTime modified = created.plusDays(1);
		final LocalDateTime publishedAt = created.plusDays(2);
		final LocalDateTime submittedAt = created.plusDays(3);
		final LocalDateTime reviewedAt = created.plusDays(4);
		final LocalDateTime updatedAt = created.plusDays(5);
		final ArrayList<com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardInDeckEntity> cards =
				new ArrayList<>();
		final DeckEntity entity = new DeckEntity();
		entity.setId(11L);
		entity.setName("Before");
		entity.setDescription("Before description");
		entity.setParentDeckId(12L);
		entity.setTournament("Before tournament");
		entity.setIsPrivate(true);
		entity.setCreated(created);
		entity.setModified(modified);
		entity.setFormatId(13L);
		entity.setUserId(14L);
		entity.setShareUrl("https://example.test/share");
		entity.setFolderId(15L);
		entity.setCoverCardId(16L);
		entity.setCoverManual(true);
		entity.setCompanionCardId(17L);
		entity.setStatus(DeckStatus.PENDING_REVIEW.getValue());
		entity.setVersion(18L);
		entity.setPublishedAt(publishedAt);
		entity.setSubmittedAt(submittedAt);
		entity.setReviewedAt(reviewedAt);
		entity.setReviewedBy(19L);
		entity.setReviewNote("Existing review");
		entity.setCards(cards);

		final Deck update = Deck.builder()
				.name("After")
				.description("After description")
				.parentDeckId(null)
				.tournament("After tournament")
				.isPrivate(false)
				.created(null)
				.modified(updatedAt)
				.formatId(20L)
				.userId(null)
				.shareUrl(null)
				.folderId(null)
				.coverCardId(null)
				.companionCardId(null)
				.status(null)
				.version(null)
				.publishedAt(null)
				.submittedAt(null)
				.reviewedAt(null)
				.reviewedBy(null)
				.reviewNote(null)
				.build();

		this.mapper.updateEntity(update, entity);

		assertThat(entity.getName()).isEqualTo("After");
		assertThat(entity.getDescription()).isEqualTo("After description");
		assertThat(entity.getTournament()).isEqualTo("After tournament");
		assertThat(entity.getIsPrivate()).isFalse();
		assertThat(entity.getFormatId()).isEqualTo(20L);
		assertThat(entity.getId()).isEqualTo(11L);
		assertThat(entity.getParentDeckId()).isEqualTo(12L);
		assertThat(entity.getCreated()).isEqualTo(created);
		assertThat(entity.getModified()).isEqualTo(updatedAt);
		assertThat(entity.getUserId()).isEqualTo(14L);
		assertThat(entity.getShareUrl()).isEqualTo("https://example.test/share");
		assertThat(entity.getFolderId()).isEqualTo(15L);
		assertThat(entity.getCoverCardId()).isEqualTo(16L);
		assertThat(entity.isCoverManual()).isTrue();
		assertThat(entity.getCompanionCardId()).isEqualTo(17L);
		assertThat(entity.getStatus()).isEqualTo(DeckStatus.PENDING_REVIEW.getValue());
		assertThat(entity.getVersion()).isEqualTo(18L);
		assertThat(entity.getPublishedAt()).isEqualTo(publishedAt);
		assertThat(entity.getSubmittedAt()).isEqualTo(submittedAt);
		assertThat(entity.getReviewedAt()).isEqualTo(reviewedAt);
		assertThat(entity.getReviewedBy()).isEqualTo(19L);
		assertThat(entity.getReviewNote()).isEqualTo("Existing review");
		assertThat(entity.getCards()).isSameAs(cards);
	}

	@Test
	@DisplayName("Should keep only trusted creation values and internal duplicate lineage")
	void shouldIgnoreServerManagedValuesOnCreate() {
		final LocalDateTime timestamp = LocalDateTime.of(2026, 1, 1, 10, 0);
		final Deck model = Deck.builder()
				.id(11L)
				.name("Copy")
				.description("Description")
				.created(timestamp)
				.modified(timestamp)
				.isPrivate(true)
				.tournament("Tournament")
				.shareUrl("https://example.test/forged")
				.parentDeckId(12L)
				.folderId(13L)
				.coverCardId(14L)
				.formatId(15L)
				.userId(16L)
				.version(17L)
				.companionCardId(18L)
				.status(DeckStatus.PUBLISHED)
				.publishedAt(timestamp)
				.submittedAt(timestamp)
				.reviewedAt(timestamp)
				.reviewedBy(19L)
				.reviewNote("Forged review")
				.build();

		final DeckEntity entity = this.mapper.toEntity(model);

		assertThat(entity.getId()).isNull();
		assertThat(entity.getName()).isEqualTo("Copy");
		assertThat(entity.getDescription()).isEqualTo("Description");
		assertThat(entity.getTournament()).isEqualTo("Tournament");
		assertThat(entity.getIsPrivate()).isTrue();
		assertThat(entity.getFormatId()).isEqualTo(15L);
		assertThat(entity.getUserId()).isEqualTo(16L);
		assertThat(entity.getParentDeckId()).isEqualTo(12L);
		assertThat(entity.getCreated()).isEqualTo(timestamp);
		assertThat(entity.getModified()).isEqualTo(timestamp);
		assertThat(entity.getShareUrl()).isNull();
		assertThat(entity.getFolderId()).isNull();
		assertThat(entity.getCoverCardId()).isNull();
		assertThat(entity.isCoverManual()).isFalse();
		assertThat(entity.getVersion()).isEqualTo(1L);
		assertThat(entity.getCompanionCardId()).isEqualTo(18L);
		assertThat(entity.getStatus()).isNull();
		assertThat(entity.getPublishedAt()).isNull();
		assertThat(entity.getSubmittedAt()).isNull();
		assertThat(entity.getReviewedAt()).isNull();
		assertThat(entity.getReviewedBy()).isNull();
		assertThat(entity.getReviewNote()).isNull();
	}
}
