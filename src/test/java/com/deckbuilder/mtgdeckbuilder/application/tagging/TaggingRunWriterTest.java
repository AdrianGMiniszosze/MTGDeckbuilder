package com.deckbuilder.mtgdeckbuilder.application.tagging;

import com.deckbuilder.mtgdeckbuilder.infrastructure.TagRecommendationRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.TaggingRunItemRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.TaggingRunRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.TaggingVocabularyGapRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.TagRecommendationEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.TaggingRunEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.TaggingRunItemEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.TaggingVocabularyGapEntity;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingModelFace;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingModelRequest;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingRunRequest;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingVocabularyEntry;
import com.deckbuilder.mtgdeckbuilder.model.tagging.ValidatedTaggingOutput;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TaggingRunWriterTest {
	private final TaggingRunRepository runs = mock(TaggingRunRepository.class);
	private final TaggingRunItemRepository items = mock(TaggingRunItemRepository.class);
	private final TagRecommendationRepository recommendations = mock(TagRecommendationRepository.class);
	private final TaggingVocabularyGapRepository gaps = mock(TaggingVocabularyGapRepository.class);
	private final TaggingRunWriterImpl writer = new TaggingRunWriterImpl(
			this.runs, this.items, this.recommendations, this.gaps);

	@Test
	void requiresPersistentVocabularyAndStartsRunWithProviderVersions() {
		final TaggingVocabularySnapshot unpersisted = new TaggingVocabularySnapshot(null, "a".repeat(64), List.of());
		assertThatThrownBy(() -> this.writer.startRun(
				new TaggingRunRequest("full", false, null, null), unpersisted, "fixture", "model"))
				.isInstanceOf(IllegalArgumentException.class);
		verify(this.runs, never()).save(any());

		final TaggingVocabularySnapshot persisted = new TaggingVocabularySnapshot(7L, "b".repeat(64), List.of());
		final TaggingRunContext context = this.writer.startRun(
				new TaggingRunRequest("full", false, null, null), persisted, "fixture", "model");

		assertThat(context.vocabularyVersion()).isEqualTo(7L);
		assertThat(context.vocabularyFingerprint()).isEqualTo("b".repeat(64));
		final ArgumentCaptor<TaggingRunEntity> run = ArgumentCaptor.forClass(TaggingRunEntity.class);
		verify(this.runs).save(run.capture());
		assertThat(run.getValue().getStatus()).isEqualTo("running");
		assertThat(run.getValue().getProvider()).isEqualTo("fixture");
		assertThat(run.getValue().getModel()).isEqualTo("model");
		assertThat(run.getValue().getPlaybookVersion()).isEqualTo("0.2");
	}

	@Test
	void writesFallbackRecommendationsAndGapsAndRecordsAbstention() {
		final TaggingRunContext run = context();
		final TaggingCardInput card = fallbackCard();
		final UUID tagId = UUID.randomUUID();
		final var assignment = new ValidatedTaggingOutput.TaggingAssignment(
				tagId, "weak", "medium", "Front: Rules text.");
		final var gap = new ValidatedTaggingOutput.TaggingVocabularyGap("new-key", "Missing concept.");

		this.writer.writeOutput(run, card, new ValidatedTaggingOutput(
				null, 42L, List.of(assignment), false, null, List.of(gap)));
		this.writer.writeOutput(run, card, new ValidatedTaggingOutput(
				null, 42L, List.of(), true, "Unclear rules.", List.of()));

		verify(this.recommendations).supersedePendingFallback(42L, tagId);
		final ArgumentCaptor<TagRecommendationEntity> recommendation =
				ArgumentCaptor.forClass(TagRecommendationEntity.class);
		verify(this.recommendations).save(recommendation.capture());
		assertThat(recommendation.getValue().getFallbackCardId()).isEqualTo(42L);
		assertThat(recommendation.getValue().getOracleId()).isNull();
		assertThat(recommendation.getValue().getStatus()).isEqualTo("pending");
		final ArgumentCaptor<TaggingVocabularyGapEntity> storedGap =
				ArgumentCaptor.forClass(TaggingVocabularyGapEntity.class);
		verify(this.gaps).save(storedGap.capture());
		assertThat(storedGap.getValue().getSuggestedKey()).isEqualTo("new-key");
		assertThat(storedGap.getValue().getFallbackCardId()).isEqualTo(42L);

		final ArgumentCaptor<TaggingRunItemEntity> items = ArgumentCaptor.forClass(TaggingRunItemEntity.class);
		verify(this.items, org.mockito.Mockito.times(2)).save(items.capture());
		assertThat(items.getAllValues()).extracting(TaggingRunItemEntity::getOutcome)
				.containsExactly("proposed", "abstained");
	}

	@Test
	void storesOnlyKnownFailureCodesAndWritesUnchangedItems() {
		final TaggingRunContext run = context();
		final TaggingCardInput card = fallbackCard();
		this.writer.writeFailure(run, card, "MODEL_UNAVAILABLE");
		this.writer.writeFailure(run, card, "provider secret");
		this.writer.writeSkipped(run, card);

		final ArgumentCaptor<TaggingRunItemEntity> items = ArgumentCaptor.forClass(TaggingRunItemEntity.class);
		verify(this.items, org.mockito.Mockito.times(3)).save(items.capture());
		assertThat(items.getAllValues()).extracting(TaggingRunItemEntity::getErrorCode)
				.containsExactly("MODEL_UNAVAILABLE", "CARD_INPUT_INVALID", null);
		assertThat(items.getAllValues()).extracting(TaggingRunItemEntity::getOutcome)
				.containsExactly("failed", "failed", "skipped_unchanged");
	}

	@Test
	void finishesRunAndReportsMissingRun() {
		final TaggingRunContext context = context();
		final TaggingRunEntity run = new TaggingRunEntity();
		run.setId(context.runId());
		when(this.runs.findById(context.runId())).thenReturn(Optional.of(run));

		this.writer.finishRun(context, 4, 2, 1, 1, 1, 250);

		assertThat(run.getStatus()).isEqualTo("completed");
		assertThat(run.getProcessedCount()).isEqualTo(4);
		assertThat(run.getSkippedCount()).isEqualTo(2);
		assertThat(run.getProposedCount()).isEqualTo(1);
		assertThat(run.getAbstainedCount()).isEqualTo(1);
		assertThat(run.getFailedCount()).isEqualTo(1);
		assertThat(run.getDurationMillis()).isEqualTo(250L);
		assertThat(run.getCompletedAt()).isNotNull();

		when(this.runs.findById(context.runId())).thenReturn(Optional.empty());
		assertThatThrownBy(() -> this.writer.finishRun(context, 0, 0, 0, 0, 0, 0))
				.isInstanceOf(IllegalStateException.class)
				.hasMessage("TAGGING_RUN_NOT_FOUND");
	}

	private static TaggingRunContext context() {
		return new TaggingRunContext(UUID.randomUUID(), "full", "fixture", "model", "0.2", 7L, "b".repeat(64));
	}

	private static TaggingCardInput fallbackCard() {
		final TaggingModelRequest request = new TaggingModelRequest("0.2", null, 42L,
				List.of(new TaggingModelFace(0, "Front", "Rules text.", "Sorcery")),
				List.of(), "normal", List.<TaggingVocabularyEntry>of());
		return new TaggingCardInput(request, "c".repeat(64));
	}
}
