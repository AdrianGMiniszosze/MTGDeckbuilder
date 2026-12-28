package com.deckbuilder.mtgdeckbuilder.contract.mapper;

import com.deckbuilder.mtgdeckbuilder.model.tagging.TagRecommendationView;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingRunItemView;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingRunView;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingVocabularyGapView;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class TaggingReviewMapperTest {
	private final TaggingReviewMapper mapper = new TaggingReviewMapper();

	@Test
	void mapsFallbackIdentitiesNullableReviewAndRunningRunToAdminDtos() {
		final UUID recommendationId = UUID.randomUUID();
		final UUID runId = UUID.randomUUID();
		final UUID tagId = UUID.randomUUID();
		final OffsetDateTime now = OffsetDateTime.now();
		final TagRecommendationView recommendation = new TagRecommendationView(
				recommendationId, runId, null, 42L, tagId, "weak", "low", "Front: Evidence.",
				"pending", now, null, null, null, false);
		final TaggingRunView run = new TaggingRunView(runId, "pilot", "running", null, null, null, "0.2",
				1L, "a".repeat(64), 1, 0, 0, 0, 0, null, null, null, null, now, null);
		final TaggingRunItemView item = new TaggingRunItemView(
				UUID.randomUUID(), null, 42L, "b".repeat(64), "skipped_unchanged", null, now);
		final TaggingVocabularyGapView gap = new TaggingVocabularyGapView(
				UUID.randomUUID(), runId, null, 42L, null, "Missing concept.", now);
		final PageRequest page = PageRequest.of(0, 1);

		assertThat(this.mapper.toDto(recommendation)).isNotNull();
		assertThat(this.mapper.toRecommendationList(new PageImpl<>(List.of(recommendation), page, 2))
				.getTotal_count()).isEqualTo(2);
		assertThat(this.mapper.toDto(run)).isNotNull();
		assertThat(this.mapper.toRunList(new PageImpl<>(List.of(run), page, 2)).getItems()).hasSize(1);
		assertThat(this.mapper.toDto(item)).isNotNull();
		assertThat(this.mapper.toRunItemList(new PageImpl<>(List.of(item), page, 2)).getItems()).hasSize(1);
		assertThat(this.mapper.toDto(gap)).isNotNull();
		assertThat(this.mapper.toGapList(new PageImpl<>(List.of(gap), page, 2)).getItems()).hasSize(1);
	}
}
