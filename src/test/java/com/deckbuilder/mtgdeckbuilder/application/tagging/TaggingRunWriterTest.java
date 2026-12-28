package com.deckbuilder.mtgdeckbuilder.application.tagging;

import com.deckbuilder.mtgdeckbuilder.infrastructure.TagRecommendationRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.TaggingRunItemRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.TaggingRunRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.TaggingVocabularyGapRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.TaggingRunNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.TagRecommendationEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.TaggingRunEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.TaggingRunItemEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.TaggingVocabularyGapEntity;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingModelFace;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingModelRequest;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingPlaybook;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingRunRequest;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingVocabularyEntry;
import com.deckbuilder.mtgdeckbuilder.model.tagging.ValidatedTaggingOutput;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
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
	void requiresPersistentVocabularyAndStartsRunWithPlaybookAndProviderVersions() {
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
		assertThat(run.getValue().getPlaybookVersion()).isEqualTo(TaggingPlaybook.VERSION);
	}

	@Test
	void writesFallbackRecommendationsAndGapsAndSupersedesRemovedOrAbstainedTags() {
		final TaggingRunContext run = context();
		final TaggingCardInput card = fallbackCard();
		final UUID tagId = UUID.randomUUID();
		final var assignment = new ValidatedTaggingOutput.TaggingAssignment(
				tagId, "weak", "medium", "Front: Rules text.");
		final var gap = new ValidatedTaggingOutput.TaggingVocabularyGap("new_key", "Missing concept.");

		this.writer.writeOutput(run, card, new ValidatedTaggingOutput(
				null, 42L, List.of(assignment), false, null, List.of(gap)));
		this.writer.writeOutput(run, card, new ValidatedTaggingOutput(
				null, 42L, List.of(), true, "Unclear rules.", List.of()));

		verify(this.recommendations, org.mockito.Mockito.times(2)).supersedePendingFallback(42L);
		final ArgumentCaptor<TagRecommendationEntity> recommendation =
				ArgumentCaptor.forClass(TagRecommendationEntity.class);
		verify(this.recommendations).save(recommendation.capture());
		assertThat(recommendation.getValue().getFallbackCardId()).isEqualTo(42L);
		assertThat(recommendation.getValue().getOracleId()).isNull();
		assertThat(recommendation.getValue().getStatus()).isEqualTo("pending");
		final ArgumentCaptor<TaggingVocabularyGapEntity> storedGap =
				ArgumentCaptor.forClass(TaggingVocabularyGapEntity.class);
		verify(this.gaps).save(storedGap.capture());
		assertThat(storedGap.getValue().getSuggestedKey()).isEqualTo("new_key");
		assertThat(storedGap.getValue().getFallbackCardId()).isEqualTo(42L);

		final ArgumentCaptor<TaggingRunItemEntity> items = ArgumentCaptor.forClass(TaggingRunItemEntity.class);
		verify(this.items, org.mockito.Mockito.times(2)).save(items.capture());
		assertThat(items.getAllValues()).extracting(TaggingRunItemEntity::getOutcome)
				.containsExactly("proposed", "abstained");
	}

	@Test
	void oracleOutputSupersedesMissingAndAbstainedPendingRecommendations() {
		final TaggingRunContext run = context();
		final TaggingCardInput card = oracleCard();
		final UUID tagId = UUID.randomUUID();
		final var assignment = new ValidatedTaggingOutput.TaggingAssignment(
				tagId, "strong", "high", "Front: Rules text.");

		this.writer.writeOutput(run, card, new ValidatedTaggingOutput(
				card.request().oracleId(), null, List.of(assignment), false, null, List.of()));
		this.writer.writeOutput(run, card, new ValidatedTaggingOutput(
				card.request().oracleId(), null, List.of(), true, null, List.of()));

		verify(this.recommendations, org.mockito.Mockito.times(2)).supersedePendingOracle(card.request().oracleId());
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
	void persistsAndReadsCheckpoints() {
		final TaggingRunContext context = context();
		final TaggingRunEntity run = new TaggingRunEntity();
		run.setId(context.runId());
		final var cursor = new TaggingCardCursor(UUID.randomUUID(), 42L);
		when(this.runs.findById(context.runId())).thenReturn(Optional.of(run));

		this.writer.updateCheckpoint(context, cursor);

		assertThat(run.getCheckpointOracleId()).isEqualTo(cursor.oracleId());
		assertThat(run.getCheckpointCardId()).isEqualTo(42L);
		assertThat(this.writer.readCheckpoint(context.runId())).isEqualTo(cursor);
		run.setCheckpointCardId(null);
		assertThat(this.writer.readCheckpoint(context.runId())).isNull();

		final UUID missing = UUID.randomUUID();
		when(this.runs.findById(missing)).thenReturn(Optional.empty());
		assertThatThrownBy(() -> this.writer.updateCheckpoint(
				new TaggingRunContext(missing, "full", "fixture", "model", "0.2", 7L, "b".repeat(64)), cursor))
				.isInstanceOf(IllegalStateException.class)
				.hasMessage("TAGGING_RUN_NOT_FOUND");
		assertThatThrownBy(() -> this.writer.readCheckpoint(missing))
				.isInstanceOf(TaggingRunNotFoundException.class);
	}

	@Test
	void completesAndFailsRunsWithUsageAndSanitizedErrorCodes() {
		final TaggingRunContext context = context();
		final TaggingRunEntity run = new TaggingRunEntity();
		run.setId(context.runId());
		when(this.runs.findById(context.runId())).thenReturn(Optional.of(run));

		this.writer.finishRun(context, new TaggingRunCompletion("completed", "ignored", 4, 2, 1, 1, 1,
				250, 100L, 50L, new BigDecimal("0.75")));

		assertThat(run.getStatus()).isEqualTo("completed");
		assertThat(run.getErrorCode()).isNull();
		assertThat(run.getProcessedCount()).isEqualTo(4);
		assertThat(run.getSkippedCount()).isEqualTo(2);
		assertThat(run.getProposedCount()).isEqualTo(1);
		assertThat(run.getAbstainedCount()).isEqualTo(1);
		assertThat(run.getFailedCount()).isEqualTo(1);
		assertThat(run.getInputTokens()).isEqualTo(100L);
		assertThat(run.getOutputTokens()).isEqualTo(50L);
		assertThat(run.getEstimatedCost()).isEqualByComparingTo("0.75");
		assertThat(run.getDurationMillis()).isEqualTo(250L);
		assertThat(run.getCompletedAt()).isNotNull();

		this.writer.finishRun(context, new TaggingRunCompletion("failed", "BUDGET_EXCEEDED", 0, 0, 0, 0, 0,
				10, null, null, null));
		assertThat(run.getStatus()).isEqualTo("failed");
		assertThat(run.getErrorCode()).isEqualTo("BUDGET_EXCEEDED");

		this.writer.finishRun(context, new TaggingRunCompletion("failed", "secret", 0, 0, 0, 0, 0,
				10, null, null, null));
		assertThat(run.getErrorCode()).isEqualTo("INTERNAL_ERROR");

		this.writer.finishRun(context, new TaggingRunCompletion("failed", null, 0, 0, 0, 0, 0,
				10, null, null, null));
		assertThat(run.getErrorCode()).isEqualTo("INTERNAL_ERROR");

		assertThatThrownBy(() -> this.writer.finishRun(context,
				new TaggingRunCompletion("running", null, 0, 0, 0, 0, 0, 0, null, null, null)))
				.isInstanceOf(IllegalArgumentException.class);

		final UUID missing = UUID.randomUUID();
		when(this.runs.findById(missing)).thenReturn(Optional.empty());
		assertThatThrownBy(() -> this.writer.finishRun(
				new TaggingRunContext(missing, "full", "fixture", "model", "0.2", 7L, "b".repeat(64)),
				new TaggingRunCompletion("completed", null, 0, 0, 0, 0, 0, 0, null, null, null)))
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

	private static TaggingCardInput oracleCard() {
		final TaggingModelRequest request = new TaggingModelRequest("0.2", UUID.randomUUID(), null,
				List.of(new TaggingModelFace(0, "Front", "Rules text.", "Sorcery")),
				List.of(), "normal", List.<TaggingVocabularyEntry>of());
		return new TaggingCardInput(request, "d".repeat(64));
	}
}
