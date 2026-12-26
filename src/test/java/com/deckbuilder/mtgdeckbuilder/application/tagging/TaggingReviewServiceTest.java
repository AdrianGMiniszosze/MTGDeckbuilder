package com.deckbuilder.mtgdeckbuilder.application.tagging;

import com.deckbuilder.mtgdeckbuilder.infrastructure.CanonicalCardTagAssignmentRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CanonicalCardTagAuditRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CanonicalCardTagRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.TagRecommendationRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.TaggingRunRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CanonicalCardTagAssignmentEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CanonicalCardTagAuditEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CanonicalCardTagEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.TagRecommendationEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.TaggingRunEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.TaggingReviewConflictException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.TaggingRecommendationNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.TaggingRunNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.CanonicalCardTagNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidTaggingReviewRequestException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.ForbiddenOperationException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.CurrentActorProvider;
import com.deckbuilder.mtgdeckbuilder.model.Actor;
import org.springframework.dao.DataIntegrityViolationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verifyNoInteractions;

class TaggingReviewServiceTest {
	private final TagRecommendationRepository recommendations = mock(TagRecommendationRepository.class);
	private final TaggingRunRepository runs = mock(TaggingRunRepository.class);
	private final com.deckbuilder.mtgdeckbuilder.infrastructure.TaggingRunItemRepository items =
			mock(com.deckbuilder.mtgdeckbuilder.infrastructure.TaggingRunItemRepository.class);
	private final com.deckbuilder.mtgdeckbuilder.infrastructure.TaggingVocabularyGapRepository gaps =
			mock(com.deckbuilder.mtgdeckbuilder.infrastructure.TaggingVocabularyGapRepository.class);
	private final CanonicalCardTagRepository tags = mock(CanonicalCardTagRepository.class);
	private final CanonicalCardTagAssignmentRepository assignments = mock(CanonicalCardTagAssignmentRepository.class);
	private final CanonicalCardTagAuditRepository audits = mock(CanonicalCardTagAuditRepository.class);
	private final CurrentActorProvider actors = mock(CurrentActorProvider.class);
	private final TaggingReviewService service = new TaggingReviewService(
			this.recommendations, this.runs, this.items, this.gaps, this.tags, this.assignments, this.audits,
			this.actors);

	@BeforeEach
	void setUp() {
		when(this.actors.requireActor()).thenReturn(new Actor(1L, "admin", true));
	}

	@Test
	void nonAdminCannotReadOrApproveTaggingRecommendations() {
		when(this.actors.requireActor()).thenReturn(new Actor(2L, "user", false));

		assertThatThrownBy(() -> this.service.findRecommendations(null, null, null, null, null,
				org.springframework.data.domain.Pageable.unpaged()))
				.isInstanceOf(ForbiddenOperationException.class);
		assertThatThrownBy(() -> this.service.approve(UUID.randomUUID(), "admin"))
				.isInstanceOf(ForbiddenOperationException.class);
		verifyNoInteractions(this.recommendations);
	}

	@Test
	void approvalPromotesValidatedEvidenceAndWritesMinimalAudit() {
		final TagRecommendationEntity recommendation = pendingRecommendation();
		final TaggingRunEntity run = run(recommendation.getRunId());
		final CanonicalCardTagEntity tag = activeTag(recommendation.getTagId());
		when(this.recommendations.findByIdForUpdate(recommendation.getId())).thenReturn(Optional.of(recommendation));
		when(this.runs.findById(run.getId())).thenReturn(Optional.of(run));
		when(this.tags.findById(tag.getId())).thenReturn(Optional.of(tag));
		when(this.assignments.findByTagIdAndOracleId(tag.getId(), recommendation.getOracleId()))
				.thenReturn(Optional.empty());

		final var result = this.service.approve(recommendation.getId(), "admin@example.com");

		assertThat(result.status()).isEqualTo("approved");
		assertThat(recommendation.getReviewedBy()).isEqualTo("admin@example.com");
		assertThat(recommendation.getReviewedAt()).isNotNull();
		verify(this.assignments).saveAndFlush(any(CanonicalCardTagAssignmentEntity.class));
		verify(this.audits).save(any(CanonicalCardTagAuditEntity.class));
	}

	@Test
	void manualOrLockedAssignmentBlocksApprovalWithoutChangingRecommendation() {
		final TagRecommendationEntity recommendation = pendingRecommendation();
		final TaggingRunEntity run = run(recommendation.getRunId());
		final CanonicalCardTagEntity tag = activeTag(recommendation.getTagId());
		final CanonicalCardTagAssignmentEntity lockedAssignment = new CanonicalCardTagAssignmentEntity();
		lockedAssignment.setSource("manual");
		lockedAssignment.setLocked(true);
		when(this.recommendations.findByIdForUpdate(recommendation.getId())).thenReturn(Optional.of(recommendation));
		when(this.runs.findById(run.getId())).thenReturn(Optional.of(run));
		when(this.tags.findById(tag.getId())).thenReturn(Optional.of(tag));
		when(this.assignments.findByTagIdAndOracleId(tag.getId(), recommendation.getOracleId()))
				.thenReturn(Optional.of(lockedAssignment));

		assertThatThrownBy(() -> this.service.approve(recommendation.getId(), "admin"))
				.isInstanceOf(TaggingReviewConflictException.class);
		assertThat(recommendation.getStatus()).isEqualTo("pending");
		verify(this.assignments, never()).save(any());
		verify(this.audits, never()).save(any());
	}

	@Test
	void rejectRecordsReviewerAndNoteWithoutChangingAssignments() {
		final TagRecommendationEntity recommendation = pendingRecommendation();
		when(this.recommendations.findByIdForUpdate(recommendation.getId())).thenReturn(Optional.of(recommendation));

		final var result = this.service.reject(recommendation.getId(), "Needs more evidence", "admin");

		assertThat(result.status()).isEqualTo("rejected");
		assertThat(recommendation.getReviewNote()).isEqualTo("Needs more evidence");
		verify(this.assignments, never()).save(any());
		verify(this.audits).save(any(CanonicalCardTagAuditEntity.class));
	}

	@Test
	void approvalUpdatesExistingAiAssignmentForFallbackCard() {
		final TagRecommendationEntity recommendation = pendingRecommendation();
		recommendation.setOracleId(null);
		recommendation.setFallbackCardId(42L);
		final TaggingRunEntity run = run(recommendation.getRunId());
		final CanonicalCardTagEntity tag = activeTag(recommendation.getTagId());
		final CanonicalCardTagAssignmentEntity existing = new CanonicalCardTagAssignmentEntity();
		existing.setId(UUID.randomUUID());
		existing.setFallbackCardId(42L);
		existing.setTagId(tag.getId());
		existing.setSource("ai_text");
		when(this.recommendations.findByIdForUpdate(recommendation.getId())).thenReturn(Optional.of(recommendation));
		when(this.runs.findById(run.getId())).thenReturn(Optional.of(run));
		when(this.tags.findById(tag.getId())).thenReturn(Optional.of(tag));
		when(this.assignments.findByTagIdAndFallbackCardId(tag.getId(), 42L)).thenReturn(Optional.of(existing));

		assertThat(this.service.approve(recommendation.getId(), "admin").status()).isEqualTo("approved");

		assertThat(existing.getSource()).isEqualTo("ai_text");
		assertThat(existing.getFallbackCardId()).isEqualTo(42L);
		assertThat(existing.getEvidence()).isEqualTo(recommendation.getEvidence());
		verify(this.assignments).saveAndFlush(existing);
	}

	@Test
	void missingRecordsAndRunChildrenReturnNotFound() {
		final UUID missingId = UUID.randomUUID();
		when(this.recommendations.findByIdForUpdate(missingId)).thenReturn(Optional.empty());
		assertThatThrownBy(() -> this.service.approve(missingId, "admin"))
				.isInstanceOf(TaggingRecommendationNotFoundException.class);
		assertThatThrownBy(() -> this.service.findRecommendation(missingId))
				.isInstanceOf(TaggingRecommendationNotFoundException.class);
		assertThatThrownBy(() -> this.service.findRun(missingId))
				.isInstanceOf(TaggingRunNotFoundException.class);
		assertThatThrownBy(() -> this.service.findRunItems(missingId, null,
				org.springframework.data.domain.PageRequest.of(0, 20)))
				.isInstanceOf(TaggingRunNotFoundException.class);
		assertThatThrownBy(() -> this.service.findVocabularyGaps(missingId, null,
				org.springframework.data.domain.PageRequest.of(0, 20)))
				.isInstanceOf(TaggingRunNotFoundException.class);

		final TagRecommendationEntity recommendation = pendingRecommendation();
		when(this.recommendations.findByIdForUpdate(recommendation.getId())).thenReturn(Optional.of(recommendation));
		when(this.runs.findById(recommendation.getRunId())).thenReturn(Optional.empty());
		assertThatThrownBy(() -> this.service.approve(recommendation.getId(), "admin"))
				.isInstanceOf(TaggingRunNotFoundException.class);

		final TagRecommendationEntity missingTagRecommendation = pendingRecommendation();
		when(this.recommendations.findByIdForUpdate(missingTagRecommendation.getId()))
				.thenReturn(Optional.of(missingTagRecommendation));
		when(this.runs.findById(missingTagRecommendation.getRunId()))
				.thenReturn(Optional.of(run(missingTagRecommendation.getRunId())));
		when(this.tags.findById(missingTagRecommendation.getTagId())).thenReturn(Optional.empty());
		assertThatThrownBy(() -> this.service.approve(missingTagRecommendation.getId(), "admin"))
				.isInstanceOf(CanonicalCardTagNotFoundException.class);
	}

	@Test
	void databaseAssignmentConflictAndInvalidRejectionDoNotReviewRecommendation() {
		final TagRecommendationEntity recommendation = pendingRecommendation();
		final TaggingRunEntity run = run(recommendation.getRunId());
		final CanonicalCardTagEntity tag = activeTag(recommendation.getTagId());
		when(this.recommendations.findByIdForUpdate(recommendation.getId())).thenReturn(Optional.of(recommendation));
		when(this.runs.findById(run.getId())).thenReturn(Optional.of(run));
		when(this.tags.findById(tag.getId())).thenReturn(Optional.of(tag));
		when(this.assignments.findByTagIdAndOracleId(tag.getId(), recommendation.getOracleId()))
				.thenReturn(Optional.empty());
		org.mockito.Mockito.doThrow(new DataIntegrityViolationException("duplicate"))
				.when(this.assignments).saveAndFlush(any(CanonicalCardTagAssignmentEntity.class));

		assertThatThrownBy(() -> this.service.approve(recommendation.getId(), "admin"))
				.isInstanceOf(TaggingReviewConflictException.class);
		assertThat(recommendation.getStatus()).isEqualTo("pending");
		verify(this.audits, never()).save(any());

		assertThatThrownBy(() -> this.service.reject(recommendation.getId(), "x".repeat(501), "admin"))
				.isInstanceOf(InvalidTaggingReviewRequestException.class);
		assertThat(recommendation.getStatus()).isEqualTo("pending");
	}

	@Test
	void inactiveTagAndPreviouslyReviewedRecommendationCannotBeApproved() {
		final TagRecommendationEntity recommendation = pendingRecommendation();
		final TaggingRunEntity run = run(recommendation.getRunId());
		final CanonicalCardTagEntity inactiveTag = activeTag(recommendation.getTagId());
		inactiveTag.setStatus("merged");
		when(this.recommendations.findByIdForUpdate(recommendation.getId())).thenReturn(Optional.of(recommendation));
		when(this.runs.findById(run.getId())).thenReturn(Optional.of(run));
		when(this.tags.findById(inactiveTag.getId())).thenReturn(Optional.of(inactiveTag));

		assertThatThrownBy(() -> this.service.approve(recommendation.getId(), "admin"))
				.isInstanceOf(TaggingReviewConflictException.class);
		recommendation.setStatus("rejected");
		assertThatThrownBy(() -> this.service.approve(recommendation.getId(), "admin"))
				.isInstanceOf(TaggingReviewConflictException.class);
		verify(this.assignments, never()).saveAndFlush(any());
	}

	@Test
	void reportsAssignmentConflictsOnlyForManualAdminOrLockedRows() {
		final TagRecommendationEntity recommendation = pendingRecommendation();
		when(this.recommendations.findById(recommendation.getId())).thenReturn(Optional.of(recommendation));
		final CanonicalCardTagAssignmentEntity ai = assignment("ai_text", false);
		final CanonicalCardTagAssignmentEntity manual = assignment("manual", false);
		final CanonicalCardTagAssignmentEntity admin = assignment("admin", false);
		final CanonicalCardTagAssignmentEntity locked = assignment("ai_text", true);
		when(this.assignments.findByTagIdAndOracleId(recommendation.getTagId(), recommendation.getOracleId()))
				.thenReturn(Optional.of(ai), Optional.of(manual), Optional.of(admin), Optional.of(locked));

		assertThat(this.service.findRecommendation(recommendation.getId()).assignmentConflict()).isFalse();
		assertThat(this.service.findRecommendation(recommendation.getId()).assignmentConflict()).isTrue();
		assertThat(this.service.findRecommendation(recommendation.getId()).assignmentConflict()).isTrue();
		assertThat(this.service.findRecommendation(recommendation.getId()).assignmentConflict()).isTrue();
	}

	@Test
	void allowsNullReviewNoteAndUsesUnknownActorWhenMissing() {
		final TagRecommendationEntity recommendation = pendingRecommendation();
		when(this.recommendations.findByIdForUpdate(recommendation.getId())).thenReturn(Optional.of(recommendation));

		final var result = this.service.reject(recommendation.getId(), null, " ");
		final TagRecommendationEntity unknownActor = pendingRecommendation();
		when(this.recommendations.findByIdForUpdate(unknownActor.getId())).thenReturn(Optional.of(unknownActor));
		final var nullActorResult = this.service.reject(unknownActor.getId(), null, null);

		assertThat(result.reviewedBy()).isEqualTo("unknown");
		assertThat(result.reviewNote()).isNull();
		assertThat(nullActorResult.reviewedBy()).isEqualTo("unknown");
	}

	@Test
	void returnsEmptyRunItemsAndVocabularyGapsForExistingRun() {
		final UUID runId = UUID.randomUUID();
		final var page = org.springframework.data.domain.PageRequest.of(0, 20);
		when(this.runs.existsById(runId)).thenReturn(true);
		when(this.items.search(runId, null, page)).thenReturn(org.springframework.data.domain.Page.empty(page));
		when(this.gaps.search(runId, null, page)).thenReturn(org.springframework.data.domain.Page.empty(page));

		assertThat(this.service.findRunItems(runId, null, page)).isEmpty();
		assertThat(this.service.findVocabularyGaps(runId, null, page)).isEmpty();
	}

	@Test
	void listsVocabularyGapsAcrossAllRunsWhenRunIdIsOmitted() {
		final UUID oracleId = UUID.randomUUID();
		final var page = org.springframework.data.domain.PageRequest.of(0, 20);
		when(this.gaps.search(null, oracleId, page)).thenReturn(org.springframework.data.domain.Page.empty(page));

		assertThat(this.service.findVocabularyGaps(null, oracleId, page)).isEmpty();
		verify(this.runs, never()).existsById(any());
	}

	private static TagRecommendationEntity pendingRecommendation() {
		final TagRecommendationEntity entity = new TagRecommendationEntity();
		entity.setId(UUID.randomUUID());
		entity.setRunId(UUID.randomUUID());
		entity.setOracleId(UUID.randomUUID());
		entity.setTagId(UUID.randomUUID());
		entity.setIntensity("medium");
		entity.setConfidence("high");
		entity.setEvidence("Front: Create a Treasure token.");
		entity.setStatus("pending");
		entity.setCreatedAt(OffsetDateTime.now());
		return entity;
	}

	private static TaggingRunEntity run(UUID id) {
		final TaggingRunEntity entity = new TaggingRunEntity();
		entity.setId(id);
		entity.setModel("fixture-model");
		entity.setPlaybookVersion("0.2");
		entity.setVocabularyVersion(1L);
		return entity;
	}

	private static CanonicalCardTagEntity activeTag(UUID id) {
		final CanonicalCardTagEntity entity = new CanonicalCardTagEntity();
		entity.setId(id);
		entity.setTagKey("create_treasure");
		entity.setLabel("Create Treasure");
		entity.setStatus("active");
		return entity;
	}

	private static CanonicalCardTagAssignmentEntity assignment(String source, boolean locked) {
		final CanonicalCardTagAssignmentEntity entity = new CanonicalCardTagAssignmentEntity();
		entity.setSource(source);
		entity.setLocked(locked);
		return entity;
	}
}
