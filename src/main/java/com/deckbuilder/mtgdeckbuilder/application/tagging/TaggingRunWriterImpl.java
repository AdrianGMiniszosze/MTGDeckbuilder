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
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingPlaybook;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingRunRequest;
import com.deckbuilder.mtgdeckbuilder.model.tagging.ValidatedTaggingOutput;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Set;
import java.util.UUID;

@Service
public class TaggingRunWriterImpl implements TaggingRunWriter {
	private static final Set<String> ERROR_CODES = Set.of("MODEL_UNAVAILABLE", "INVALID_MODEL_OUTPUT",
			"CARD_INPUT_INVALID", "PERSISTENCE_FAILED");
	private static final Set<String> RUN_ERROR_CODES = Set.of("CARD_SOURCE_FAILED", "MODEL_UNAVAILABLE",
			"INVALID_MODEL_OUTPUT", "PERSISTENCE_FAILED", "BUDGET_EXCEEDED", "INTERNAL_ERROR",
			"ALL_CARDS_FAILED", "LEGACY_FAILURE");
	private final TaggingRunRepository runRepository;
	private final TaggingRunItemRepository itemRepository;
	private final TagRecommendationRepository recommendationRepository;
	private final TaggingVocabularyGapRepository gapRepository;

	public TaggingRunWriterImpl(TaggingRunRepository runRepository, TaggingRunItemRepository itemRepository,
			TagRecommendationRepository recommendationRepository, TaggingVocabularyGapRepository gapRepository) {
		this.runRepository = runRepository;
		this.itemRepository = itemRepository;
		this.recommendationRepository = recommendationRepository;
		this.gapRepository = gapRepository;
	}

	@Override
	@Transactional
	public TaggingRunContext startRun(TaggingRunRequest request, TaggingVocabularySnapshot vocabulary,
			String provider, String model) {
		if (vocabulary.version() == null) {
			throw new IllegalArgumentException("Persistent vocabulary version required");
		}
		final TaggingRunEntity entity = new TaggingRunEntity();
		entity.setId(UUID.randomUUID());
		entity.setMode(request.mode());
		entity.setStatus("running");
		entity.setProvider(provider);
		entity.setModel(model);
		entity.setPlaybookVersion(TaggingPlaybook.VERSION);
		entity.setVocabularyVersion(vocabulary.version());
		entity.setVocabularyFingerprint(vocabulary.fingerprint());
		entity.setStartedAt(OffsetDateTime.now());
		this.runRepository.save(entity);
		return context(entity);
	}

	@Override
	@Transactional(propagation = Propagation.REQUIRES_NEW)
	public void writeOutput(TaggingRunContext run, TaggingCardInput card, ValidatedTaggingOutput output) {
		final TaggingRunItemEntity item = item(run, card, output.abstain() ? "abstained" : "proposed", null);
		this.itemRepository.save(item);
		if (card.request().oracleId() != null) {
			this.recommendationRepository.supersedePendingOracle(card.request().oracleId());
		} else {
			this.recommendationRepository.supersedePendingFallback(card.request().cardId());
		}
		for (final ValidatedTaggingOutput.TaggingAssignment assignment : output.assignments()) {
			final TagRecommendationEntity recommendation = new TagRecommendationEntity();
			recommendation.setId(UUID.randomUUID());
			recommendation.setRunId(run.runId());
			setIdentity(recommendation, card);
			recommendation.setTagId(assignment.tagId());
			recommendation.setIntensity(assignment.intensity());
			recommendation.setConfidence(assignment.confidence());
			recommendation.setEvidence(assignment.evidence());
			recommendation.setStatus("pending");
			recommendation.setCreatedAt(OffsetDateTime.now());
			this.recommendationRepository.save(recommendation);
		}
		for (final ValidatedTaggingOutput.TaggingVocabularyGap gap : output.vocabularyGaps()) {
			final TaggingVocabularyGapEntity entity = new TaggingVocabularyGapEntity();
			entity.setId(UUID.randomUUID());
			entity.setRunId(run.runId());
			entity.setOracleId(card.request().oracleId());
			entity.setFallbackCardId(card.request().cardId());
			entity.setSuggestedKey(gap.suggestedKey());
			entity.setExplanation(gap.explanation());
			entity.setCreatedAt(OffsetDateTime.now());
			this.gapRepository.save(entity);
		}
	}

	@Override
	@Transactional(propagation = Propagation.REQUIRES_NEW)
	public void writeFailure(TaggingRunContext run, TaggingCardInput card, String errorCode) {
		if (!ERROR_CODES.contains(errorCode)) {
			errorCode = "CARD_INPUT_INVALID";
		}
		this.itemRepository.save(item(run, card, "failed", errorCode));
	}

	@Override
	@Transactional(propagation = Propagation.REQUIRES_NEW)
	public void writeSkipped(TaggingRunContext run, TaggingCardInput card) {
		this.itemRepository.save(item(run, card, "skipped_unchanged", null));
	}

	@Override
	@Transactional(propagation = Propagation.REQUIRES_NEW)
	public void updateCheckpoint(TaggingRunContext run, TaggingCardCursor cursor) {
		final TaggingRunEntity entity = this.runRepository.findById(run.runId())
				.orElseThrow(() -> new IllegalStateException("TAGGING_RUN_NOT_FOUND"));
		entity.setCheckpointOracleId(cursor.oracleId());
		entity.setCheckpointCardId(cursor.cardId());
	}

	@Override
	@Transactional(readOnly = true)
	public TaggingCardCursor readCheckpoint(UUID runId) {
		final TaggingRunEntity entity = this.runRepository.findById(runId)
				.orElseThrow(() -> new TaggingRunNotFoundException(runId));
		return entity.getCheckpointCardId() == null ? null
				: new TaggingCardCursor(entity.getCheckpointOracleId(), entity.getCheckpointCardId());
	}

	@Override
	@Transactional(propagation = Propagation.REQUIRES_NEW)
	public void finishRun(TaggingRunContext run, TaggingRunCompletion completion) {
		if (!Set.of("completed", "failed").contains(completion.status())) {
			throw new IllegalArgumentException("Invalid tagging run completion status");
		}
		final TaggingRunEntity entity = this.runRepository.findById(run.runId())
				.orElseThrow(() -> new IllegalStateException("TAGGING_RUN_NOT_FOUND"));
		final boolean failed = "failed".equals(completion.status());
		final String errorCode = failed
				? (completion.errorCode() != null && RUN_ERROR_CODES.contains(completion.errorCode())
						? completion.errorCode() : "INTERNAL_ERROR")
				: null;
		entity.setStatus(completion.status());
		entity.setErrorCode(errorCode);
		entity.setProcessedCount(completion.processed());
		entity.setSkippedCount(completion.skipped());
		entity.setProposedCount(completion.proposed());
		entity.setAbstainedCount(completion.abstained());
		entity.setFailedCount(completion.failed());
		entity.setInputTokens(completion.inputTokens());
		entity.setOutputTokens(completion.outputTokens());
		entity.setEstimatedCost(completion.estimatedCost());
		entity.setDurationMillis(completion.elapsedMillis());
		entity.setCompletedAt(OffsetDateTime.now());
	}

	private static TaggingRunContext context(TaggingRunEntity run) {
		return new TaggingRunContext(run.getId(), run.getMode(), run.getProvider(), run.getModel(),
				run.getPlaybookVersion(), run.getVocabularyVersion(), run.getVocabularyFingerprint());
	}

	private static TaggingRunItemEntity item(TaggingRunContext run, TaggingCardInput card,
			String outcome, String errorCode) {
		final TaggingRunItemEntity entity = new TaggingRunItemEntity();
		entity.setId(UUID.randomUUID());
		entity.setRunId(run.runId());
		entity.setOracleId(card.request().oracleId());
		entity.setFallbackCardId(card.request().cardId());
		entity.setContentFingerprint(card.contentFingerprint());
		entity.setOutcome(outcome);
		entity.setErrorCode(errorCode);
		entity.setCreatedAt(OffsetDateTime.now());
		return entity;
	}

	private static void setIdentity(TagRecommendationEntity entity, TaggingCardInput card) {
		entity.setOracleId(card.request().oracleId());
		entity.setFallbackCardId(card.request().cardId());
	}
}
