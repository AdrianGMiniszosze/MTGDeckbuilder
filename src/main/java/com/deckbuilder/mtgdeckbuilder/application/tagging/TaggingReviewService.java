package com.deckbuilder.mtgdeckbuilder.application.tagging;

import com.deckbuilder.mtgdeckbuilder.infrastructure.CanonicalCardTagAssignmentRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CanonicalCardTagAuditRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CanonicalCardTagRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.TagRecommendationRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.TaggingRunItemRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.TaggingRunRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.TaggingVocabularyGapRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.CanonicalCardTagNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.ForbiddenOperationException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidTaggingReviewRequestException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.TaggingRecommendationNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.TaggingReviewConflictException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.TaggingRunNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CanonicalCardTagAssignmentEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CanonicalCardTagAuditEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CanonicalCardTagEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.TagRecommendationEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.TaggingRunEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.CurrentActorProvider;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TagRecommendationView;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingRunItemView;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingRunView;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingVocabularyGapView;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

@Service
public class TaggingReviewService {
	private final TagRecommendationRepository recommendationRepository;
	private final TaggingRunRepository runRepository;
	private final TaggingRunItemRepository itemRepository;
	private final TaggingVocabularyGapRepository gapRepository;
	private final CanonicalCardTagRepository tagRepository;
	private final CanonicalCardTagAssignmentRepository assignmentRepository;
	private final CanonicalCardTagAuditRepository auditRepository;
	private final CurrentActorProvider currentActorProvider;

	public TaggingReviewService(TagRecommendationRepository recommendationRepository,
			TaggingRunRepository runRepository, TaggingRunItemRepository itemRepository,
			TaggingVocabularyGapRepository gapRepository, CanonicalCardTagRepository tagRepository,
			CanonicalCardTagAssignmentRepository assignmentRepository,
			CanonicalCardTagAuditRepository auditRepository, CurrentActorProvider currentActorProvider) {
		this.recommendationRepository = recommendationRepository;
		this.runRepository = runRepository;
		this.itemRepository = itemRepository;
		this.gapRepository = gapRepository;
		this.tagRepository = tagRepository;
		this.assignmentRepository = assignmentRepository;
		this.auditRepository = auditRepository;
		this.currentActorProvider = currentActorProvider;
	}

	public Page<TagRecommendationView> findRecommendations(String status, String confidence, UUID tagId,
			UUID oracleId, UUID runId, Pageable pageable) {
		this.requireAdmin();
		return this.recommendationRepository.search(status, confidence, tagId, oracleId, runId, pageable)
				.map(entity -> view(entity, false));
	}

	@Transactional(readOnly = true)
	public TagRecommendationView findRecommendation(UUID id) {
		this.requireAdmin();
		final TagRecommendationEntity entity = this.recommendationRepository.findById(id)
				.orElseThrow(() -> new TaggingRecommendationNotFoundException(id));
		return view(entity, assignmentConflict(entity));
	}

	@Transactional
	public TagRecommendationView approve(UUID id, String actor) {
		this.requireAdmin();
		final String reviewer = actor(actor);
		final TagRecommendationEntity recommendation = this.recommendationRepository.findByIdForUpdate(id)
				.orElseThrow(() -> new TaggingRecommendationNotFoundException(id));
		requirePending(recommendation);
		final TaggingRunEntity run = this.runRepository.findById(recommendation.getRunId())
				.orElseThrow(() -> new TaggingRunNotFoundException(recommendation.getRunId()));
		final CanonicalCardTagEntity tag = this.tagRepository.findById(recommendation.getTagId())
				.orElseThrow(() -> new CanonicalCardTagNotFoundException(recommendation.getTagId()));
		if (!"active".equals(tag.getStatus())) {
			throw new TaggingReviewConflictException("Only active canonical tags can be promoted");
		}

		final OffsetDateTime now = OffsetDateTime.now();
		final CanonicalCardTagAssignmentEntity assignment = findAssignment(recommendation);
		if (assignment != null && (assignment.isLocked()
				|| "manual".equals(assignment.getSource()) || "admin".equals(assignment.getSource()))) {
			throw new TaggingReviewConflictException("Existing manual, admin, or locked assignment blocks promotion");
		}
		final CanonicalCardTagAssignmentEntity promoted = assignment == null
				? newAssignment(recommendation, run, reviewer, now)
				: updateAssignment(assignment, recommendation, run, reviewer, now);
		try {
			this.assignmentRepository.saveAndFlush(promoted);
		} catch (DataIntegrityViolationException exception) {
			throw new TaggingReviewConflictException("An assignment already exists for this card and tag");
		}

		recommendation.setStatus("approved");
		recommendation.setReviewedBy(reviewer);
		recommendation.setReviewedAt(now);
		this.recommendationRepository.save(recommendation);
		appendAudit(reviewer, "recommendation_approved", recommendation.getId(),
				Map.of("recommendation_id", recommendation.getId().toString(),
						"assignment_id", promoted.getId().toString()));
		return view(recommendation, false);
	}

	@Transactional
	public TagRecommendationView reject(UUID id, String reviewNote, String actor) {
		this.requireAdmin();
		final TagRecommendationEntity recommendation = this.recommendationRepository.findByIdForUpdate(id)
				.orElseThrow(() -> new TaggingRecommendationNotFoundException(id));
		requirePending(recommendation);
		if (reviewNote != null && reviewNote.length() > 500) {
			throw new InvalidTaggingReviewRequestException("Review note exceeds 500 characters");
		}
		recommendation.setStatus("rejected");
		recommendation.setReviewedBy(actor(actor));
		recommendation.setReviewedAt(OffsetDateTime.now());
		recommendation.setReviewNote(reviewNote);
		this.recommendationRepository.save(recommendation);
		appendAudit(actor(actor), "recommendation_rejected", recommendation.getId(),
				Map.of("recommendation_id", recommendation.getId().toString()));
		return view(recommendation, false);
	}

	public Page<TaggingRunView> findRuns(String status, String mode, Pageable pageable) {
		this.requireAdmin();
		return this.runRepository.search(status, mode, pageable).map(TaggingReviewService::view);
	}

	public TaggingRunView findRun(UUID id) {
		this.requireAdmin();
		return view(this.runRepository.findById(id).orElseThrow(() -> new TaggingRunNotFoundException(id)));
	}

	public Page<TaggingRunItemView> findRunItems(UUID runId, String outcome, Pageable pageable) {
		this.requireAdmin();
		if (!this.runRepository.existsById(runId)) {
			throw new TaggingRunNotFoundException(runId);
		}
		return this.itemRepository.search(runId, outcome, pageable).map(TaggingReviewService::view);
	}

	public Page<TaggingVocabularyGapView> findVocabularyGaps(UUID runId, UUID oracleId, Pageable pageable) {
		this.requireAdmin();
		if (runId != null && !this.runRepository.existsById(runId)) {
			throw new TaggingRunNotFoundException(runId);
		}
		return this.gapRepository.search(runId, oracleId, pageable).map(TaggingReviewService::view);
	}

	private CanonicalCardTagAssignmentEntity findAssignment(TagRecommendationEntity recommendation) {
		return recommendation.getOracleId() != null
				? this.assignmentRepository.findByTagIdAndOracleId(recommendation.getTagId(),
						recommendation.getOracleId()).orElse(null)
				: this.assignmentRepository.findByTagIdAndFallbackCardId(recommendation.getTagId(),
						recommendation.getFallbackCardId()).orElse(null);
	}

	private static CanonicalCardTagAssignmentEntity newAssignment(TagRecommendationEntity recommendation,
			TaggingRunEntity run, String actor, OffsetDateTime now) {
		final CanonicalCardTagAssignmentEntity entity = new CanonicalCardTagAssignmentEntity();
		entity.setId(UUID.randomUUID());
		entity.setTagId(recommendation.getTagId());
		entity.setOracleId(recommendation.getOracleId());
		entity.setFallbackCardId(recommendation.getFallbackCardId());
		entity.setCreatedBy(actor);
		entity.setCreatedAt(now);
		return updateAssignment(entity, recommendation, run, actor, now);
	}

	private static CanonicalCardTagAssignmentEntity updateAssignment(CanonicalCardTagAssignmentEntity entity,
			TagRecommendationEntity recommendation, TaggingRunEntity run, String actor, OffsetDateTime now) {
		entity.setIntensity(recommendation.getIntensity());
		entity.setConfidence(recommendation.getConfidence());
		entity.setSource("ai_text");
		entity.setEvidence(recommendation.getEvidence());
		entity.setVocabularyVersion(run.getVocabularyVersion());
		entity.setModelVersion(run.getModel());
		entity.setPlaybookVersion(run.getPlaybookVersion());
		entity.setLocked(false);
		entity.setUpdatedBy(actor);
		entity.setUpdatedAt(now);
		return entity;
	}

	private boolean assignmentConflict(TagRecommendationEntity recommendation) {
		final CanonicalCardTagAssignmentEntity assignment = findAssignment(recommendation);
		return assignment != null && (assignment.isLocked()
				|| "manual".equals(assignment.getSource()) || "admin".equals(assignment.getSource()));
	}

	private void appendAudit(String actor, String action, UUID targetId, Map<String, Object> details) {
		final CanonicalCardTagAuditEntity audit = new CanonicalCardTagAuditEntity();
		audit.setId(UUID.randomUUID());
		audit.setActor(actor);
		audit.setAction(action);
		audit.setTargetType("recommendation");
		audit.setTargetId(targetId);
		audit.setDetails(details);
		audit.setCreatedAt(OffsetDateTime.now());
		this.auditRepository.save(audit);
	}

	private static void requirePending(TagRecommendationEntity recommendation) {
		if (!"pending".equals(recommendation.getStatus())) {
			throw new TaggingReviewConflictException("Only pending recommendations can be reviewed");
		}
	}

	private com.deckbuilder.mtgdeckbuilder.model.Actor requireAdmin() {
		final var actor = this.currentActorProvider.requireActor();
		if (!actor.admin()) {
			throw new ForbiddenOperationException("Only administrators can review card tags");
		}
		return actor;
	}

	private static String actor(String actor) {
		return actor == null || actor.isBlank() ? "unknown" : actor;
	}

	private static TagRecommendationView view(TagRecommendationEntity entity, boolean conflict) {
		return new TagRecommendationView(entity.getId(), entity.getRunId(), entity.getOracleId(),
				entity.getFallbackCardId(), entity.getTagId(), entity.getIntensity(), entity.getConfidence(),
				entity.getEvidence(), entity.getStatus(), entity.getCreatedAt(), entity.getReviewedBy(),
				entity.getReviewedAt(), entity.getReviewNote(), conflict);
	}

	private static TaggingRunView view(TaggingRunEntity entity) {
		return new TaggingRunView(entity.getId(), entity.getMode(), entity.getStatus(), entity.getErrorCode(),
				entity.getProvider(),
				entity.getModel(), entity.getPlaybookVersion(), entity.getVocabularyVersion(),
				entity.getVocabularyFingerprint(), entity.getProcessedCount(), entity.getSkippedCount(),
				entity.getProposedCount(), entity.getAbstainedCount(), entity.getFailedCount(),
				entity.getInputTokens(), entity.getOutputTokens(), entity.getEstimatedCost(),
				entity.getDurationMillis(), entity.getStartedAt(), entity.getCompletedAt());
	}

	private static TaggingRunItemView view(com.deckbuilder.mtgdeckbuilder.infrastructure.model.TaggingRunItemEntity entity) {
		return new TaggingRunItemView(entity.getId(), entity.getOracleId(), entity.getFallbackCardId(),
				entity.getContentFingerprint(), entity.getOutcome(), entity.getErrorCode(), entity.getCreatedAt());
	}

	private static TaggingVocabularyGapView view(
			com.deckbuilder.mtgdeckbuilder.infrastructure.model.TaggingVocabularyGapEntity entity) {
		return new TaggingVocabularyGapView(entity.getId(), entity.getRunId(), entity.getOracleId(),
				entity.getFallbackCardId(), entity.getSuggestedKey(), entity.getExplanation(), entity.getCreatedAt());
	}
}
