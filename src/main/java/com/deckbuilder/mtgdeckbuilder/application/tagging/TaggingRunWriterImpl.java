package com.deckbuilder.mtgdeckbuilder.application.tagging;

import com.deckbuilder.mtgdeckbuilder.infrastructure.TagRecommendationRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.TaggingRunItemRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.TaggingRunRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.TaggingVocabularyGapRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.TagRecommendationEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.TaggingRunEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.TaggingRunItemEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.TaggingVocabularyGapEntity;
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
		entity.setPlaybookVersion("0.2");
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
		for (final ValidatedTaggingOutput.TaggingAssignment assignment : output.assignments()) {
			if (card.request().oracleId() != null) {
				this.recommendationRepository.supersedePendingOracle(card.request().oracleId(), assignment.tagId());
			} else {
				this.recommendationRepository.supersedePendingFallback(card.request().cardId(), assignment.tagId());
			}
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
	public void finishRun(TaggingRunContext run, int processed, int skipped, int proposed, int abstained,
			int failed, long elapsedMillis) {
		final TaggingRunEntity entity = this.runRepository.findById(run.runId())
				.orElseThrow(() -> new IllegalStateException("TAGGING_RUN_NOT_FOUND"));
		entity.setProcessedCount(processed);
		entity.setSkippedCount(skipped);
		entity.setProposedCount(proposed);
		entity.setAbstainedCount(abstained);
		entity.setFailedCount(failed);
		entity.setDurationMillis(elapsedMillis);
		entity.setStatus("completed");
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
