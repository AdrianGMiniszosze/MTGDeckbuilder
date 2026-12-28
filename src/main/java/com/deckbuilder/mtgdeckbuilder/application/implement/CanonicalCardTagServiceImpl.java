package com.deckbuilder.mtgdeckbuilder.application.implement;

import com.deckbuilder.mtgdeckbuilder.application.CanonicalCardTagService;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CanonicalCardTagAssignmentRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CanonicalCardTagAuditRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CanonicalCardTagKeyRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CanonicalCardTagProposalRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CanonicalCardTagRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CardRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.TagRecommendationRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.CanonicalCardTagAssignmentNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.CanonicalCardTagConflictException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.CanonicalCardTagKeyConflictException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.CanonicalCardTagNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.CanonicalCardTagProposalNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.CardNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidCanonicalCardTagException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CanonicalCardTagAssignmentEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CanonicalCardTagAuditEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CanonicalCardTagEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CanonicalCardTagKeyEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CanonicalCardTagProposalEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.CurrentActorProvider;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.ForbiddenOperationException;
import com.deckbuilder.mtgdeckbuilder.model.CanonicalCardTag;
import com.deckbuilder.mtgdeckbuilder.model.CanonicalCardTagAssignment;
import com.deckbuilder.mtgdeckbuilder.model.CanonicalCardTagAssignmentData;
import com.deckbuilder.mtgdeckbuilder.model.CanonicalCardTagAssignmentSet;
import com.deckbuilder.mtgdeckbuilder.model.CanonicalCardTagAuditEvent;
import com.deckbuilder.mtgdeckbuilder.model.CanonicalCardTagData;
import com.deckbuilder.mtgdeckbuilder.model.CanonicalCardTagProposal;
import com.deckbuilder.mtgdeckbuilder.model.CanonicalCardTagProposalData;
import com.deckbuilder.mtgdeckbuilder.model.PublicCanonicalCardTag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class CanonicalCardTagServiceImpl implements CanonicalCardTagService {

	private static final Pattern KEY_PATTERN = Pattern.compile("^[a-z0-9]+(_[a-z0-9]+)*$");
	private static final Set<String> FAMILIES = Set.of("effect", "condition", "affinity");
	private static final Set<String> VISIBILITIES = Set.of("public", "internal");
	private static final Set<String> TAG_STATUSES = Set.of("active", "merged");
	private static final Set<String> PROPOSAL_STATUSES = Set.of("pending", "approved", "rejected", "merged");
	private static final Set<String> INTENSITIES = Set.of("strong", "medium", "weak");
	private static final Set<String> CONFIDENCES = Set.of("high", "medium", "low");
	private static final Comparator<PublicCanonicalCardTag> PUBLIC_ORDER = Comparator
			.comparingInt((PublicCanonicalCardTag tag) -> switch (tag.intensity()) {
				case "strong" -> 0;
				case "medium" -> 1;
				default -> 2;
			}).thenComparing(PublicCanonicalCardTag::key);

	private final CanonicalCardTagRepository tagRepository;
	private final CanonicalCardTagKeyRepository keyRepository;
	private final CanonicalCardTagAssignmentRepository assignmentRepository;
	private final CanonicalCardTagProposalRepository proposalRepository;
	private final CanonicalCardTagAuditRepository auditRepository;
	private final CardRepository cardRepository;
	private final TagRecommendationRepository recommendationRepository;
	private final CurrentActorProvider currentActorProvider;

	@Override
	@Transactional(readOnly = true)
	public Page<CanonicalCardTag> findTags(String query, String family, String visibility, String status,
			Pageable pageable) {
		this.requireAdmin();
		validateOptional(family, FAMILIES, "family");
		validateOptional(visibility, VISIBILITIES, "visibility");
		final String normalizedFamily = family == null || family.isBlank() ? null : family;
		final String normalizedVisibility = visibility == null || visibility.isBlank() ? null : visibility;
		final String normalizedStatus = status == null || status.isBlank()
				? "active" : status.trim().toLowerCase(Locale.ROOT);
		validateOptional(normalizedStatus, TAG_STATUSES, "status");
		final String normalizedQuery = query == null || query.isBlank() ? "" : escapeLike(query.trim());
		return this.tagRepository.search(normalizedQuery, normalizedFamily, normalizedVisibility, normalizedStatus, pageable)
				.map(this::toModel);
	}

	@Override
	@Transactional(readOnly = true)
	public CanonicalCardTag findTag(UUID id) {
		this.requireAdmin();
		return toModel(findTagEntity(id));
	}

	@Override
	@Transactional
	public CanonicalCardTag createTag(CanonicalCardTagData data, String actor) {
		this.requireAdmin();
		validateTagData(data);
		final String key = normalizeKey(data.tagKey());
		final List<String> aliases = normalizeAliases(data.aliases(), key);
		ensureKeysAvailable(concat(key, aliases), Set.of());

		final OffsetDateTime now = OffsetDateTime.now();
		final CanonicalCardTagEntity entity = new CanonicalCardTagEntity();
		entity.setId(UUID.randomUUID());
		entity.setTagKey(key);
		entity.setLabel(data.label().trim());
		entity.setDefinition(data.definition().trim());
		entity.setFamily(data.family());
		entity.setVisibility(data.visibility());
		entity.setStatus("active");
		entity.setVersion(1L);
		entity.setCreatedBy(actor);
		entity.setUpdatedBy(actor);
		entity.setCreatedAt(now);
		entity.setUpdatedAt(now);
		this.tagRepository.save(entity);
		saveKey(entity.getId(), key, "primary", actor, now);
		for (String alias : aliases) {
			saveKey(entity.getId(), alias, "alias", actor, now);
		}
		appendAudit(actor, "tag_created", "tag", entity.getId(),
				Map.of("tag_key", key, "family", entity.getFamily(), "visibility", entity.getVisibility()));
		return toModel(entity);
	}

	@Override
	@Transactional
	public CanonicalCardTag updateTag(UUID id, CanonicalCardTagData data, String actor) {
		this.requireAdmin();
		validateTagData(data);
		final CanonicalCardTagEntity entity = requireActiveTag(id);
		final String key = normalizeKey(data.tagKey());
		final List<String> aliases = normalizeAliases(data.aliases(), key);
		final List<CanonicalCardTagKeyEntity> oldKeys = this.keyRepository.findAllByTagId(id);
		final Set<String> ownKeys = new HashSet<>();
		oldKeys.forEach(item -> ownKeys.add(item.getAliasKey()));
		ensureKeysAvailable(concat(key, aliases), ownKeys);

		this.keyRepository.deleteAll(oldKeys);
		this.keyRepository.flush();
		entity.setTagKey(key);
		entity.setLabel(data.label().trim());
		entity.setDefinition(data.definition().trim());
		entity.setFamily(data.family());
		entity.setVisibility(data.visibility());
		entity.setVersion(entity.getVersion() + 1);
		entity.setUpdatedBy(actor);
		entity.setUpdatedAt(OffsetDateTime.now());
		this.tagRepository.save(entity);
		saveKey(id, key, "primary", actor, entity.getUpdatedAt());
		for (String alias : aliases) {
			saveKey(id, alias, "alias", actor, entity.getUpdatedAt());
		}
		appendAudit(actor, "tag_updated", "tag", id,
				Map.of("tag_key", key, "family", entity.getFamily(), "visibility", entity.getVisibility()));
		return toModel(entity);
	}

	@Override
	@Transactional
	public CanonicalCardTag addAlias(UUID id, String alias, String actor) {
		this.requireAdmin();
		final CanonicalCardTagEntity tag = requireActiveTag(id);
		final String key = normalizeKey(alias);
		ensureKeysAvailable(List.of(key), Set.of());
		final OffsetDateTime now = OffsetDateTime.now();
		saveKey(tag.getId(), key, "alias", actor, now);
		appendAudit(actor, "alias_added", "alias", tag.getId(), Map.of("alias_key", key));
		return toModel(tag);
	}

	@Override
	@Transactional
	public void removeAlias(UUID id, String alias, String actor) {
		this.requireAdmin();
		final CanonicalCardTagEntity tag = requireActiveTag(id);
		final String key = normalizeKey(alias);
		final CanonicalCardTagKeyEntity aliasEntity = this.keyRepository.findByAliasKey(key)
				.filter(item -> item.getTagId().equals(tag.getId()))
				.orElseThrow(() -> new CanonicalCardTagNotFoundException(id));
		if (!"alias".equals(aliasEntity.getKeyType())) {
			throw new InvalidCanonicalCardTagException("The primary tag key cannot be removed as an alias");
		}
		this.keyRepository.delete(aliasEntity);
		appendAudit(actor, "alias_removed", "alias", tag.getId(), Map.of("alias_key", key));
	}

	@Override
	@Transactional
	public CanonicalCardTag mergeTag(UUID sourceId, UUID targetId, String actor) {
		this.requireAdmin();
		final CanonicalCardTagEntity source = findTagEntity(sourceId);
		final CanonicalCardTagEntity target = findTagEntity(targetId);
		if (source.getId().equals(target.getId()) || !"active".equals(source.getStatus())
				|| !"active".equals(target.getStatus())) {
			throw new CanonicalCardTagConflictException("Both source and target tags must be different active tags");
		}

		for (CanonicalCardTagAssignmentEntity assignment : this.assignmentRepository.findAllByTagId(sourceId)) {
			mergeAssignment(assignment, targetId, actor);
		}
		for (CanonicalCardTagKeyEntity key : this.keyRepository.findAllByTagId(sourceId)) {
			key.setTagId(targetId);
			key.setKeyType("alias");
			this.keyRepository.save(key);
		}
		this.recommendationRepository.supersedePendingByTagId(sourceId);

		final OffsetDateTime now = OffsetDateTime.now();
		source.setStatus("merged");
		source.setMergedIntoId(targetId);
		source.setVersion(source.getVersion() + 1);
		source.setUpdatedBy(actor);
		source.setUpdatedAt(now);
		this.tagRepository.save(source);
		target.setVersion(target.getVersion() + 1);
		target.setUpdatedBy(actor);
		target.setUpdatedAt(now);
		this.tagRepository.save(target);
		appendAudit(actor, "tag_merged", "tag", sourceId, Map.of("merged_into_id", targetId.toString()));
		return toModel(target);
	}

	@Override
	@Transactional(readOnly = true)
	public Page<CanonicalCardTagProposal> findProposals(String status, Pageable pageable) {
		this.requireAdmin();
		final String normalizedStatus = status == null || status.isBlank()
				? "pending" : status.trim().toLowerCase(Locale.ROOT);
		if (!PROPOSAL_STATUSES.contains(normalizedStatus)) {
			throw new InvalidCanonicalCardTagException("Invalid proposal status");
		}
		return this.proposalRepository.findAllByStatusOrderByCreatedAtAscIdAsc(normalizedStatus, pageable)
				.map(this::toProposalModel);
	}

	@Override
	@Transactional
	public CanonicalCardTagProposal createProposal(CanonicalCardTagProposalData data, String actor) {
		this.requireAdmin();
		validateProposalData(data);
		final OffsetDateTime now = OffsetDateTime.now();
		final CanonicalCardTagProposalEntity proposal = new CanonicalCardTagProposalEntity();
		proposal.setId(UUID.randomUUID());
		proposal.setProposedKey(normalizeKey(data.proposedKey()));
		proposal.setLabel(data.label().trim());
		proposal.setDefinition(data.definition().trim());
		proposal.setFamily(data.family());
		proposal.setVisibility(data.visibility());
		proposal.setStatus("pending");
		proposal.setCreatedBy(actor);
		proposal.setCreatedAt(now);
		this.proposalRepository.save(proposal);
		appendAudit(actor, "proposal_created", "proposal", proposal.getId(),
				Map.of("proposed_key", proposal.getProposedKey()));
		return toProposalModel(proposal);
	}

	@Override
	@Transactional
	public CanonicalCardTag approveProposal(UUID proposalId, String actor) {
		this.requireAdmin();
		final CanonicalCardTagProposalEntity proposal = requirePendingProposal(proposalId);
		final CanonicalCardTag tag = createTag(new CanonicalCardTagData(proposal.getProposedKey(),
				proposal.getLabel(), proposal.getDefinition(), proposal.getFamily(),
				proposal.getVisibility(), List.of()), actor);
		proposal.setStatus("approved");
		proposal.setReviewedBy(actor);
		proposal.setReviewedAt(OffsetDateTime.now());
		this.proposalRepository.save(proposal);
		appendAudit(actor, "proposal_approved", "proposal", proposalId, Map.of("tag_id", tag.id().toString()));
		return tag;
	}

	@Override
	@Transactional
	public CanonicalCardTagProposal rejectProposal(UUID proposalId, String note, String actor) {
		this.requireAdmin();
		if (note == null || note.isBlank() || note.length() > 1000) {
			throw new InvalidCanonicalCardTagException("Review note is required and must be at most 1000 characters");
		}
		final CanonicalCardTagProposalEntity proposal = requirePendingProposal(proposalId);
		proposal.setStatus("rejected");
		proposal.setReviewNote(note.trim());
		proposal.setReviewedBy(actor);
		proposal.setReviewedAt(OffsetDateTime.now());
		this.proposalRepository.save(proposal);
		appendAudit(actor, "proposal_rejected", "proposal", proposalId, Map.of("review_note", note.trim()));
		return toProposalModel(proposal);
	}

	@Override
	@Transactional
	public CanonicalCardTagProposal mergeProposal(UUID proposalId, UUID targetId, String actor) {
		this.requireAdmin();
		final CanonicalCardTagProposalEntity proposal = requirePendingProposal(proposalId);
		final CanonicalCardTagEntity target = requireActiveTag(targetId);
		final String proposedKey = normalizeKey(proposal.getProposedKey());
		final CanonicalCardTagKeyEntity existingKey = this.keyRepository.findByAliasKey(proposedKey).orElse(null);
		if (existingKey == null) {
			saveKey(targetId, proposedKey, "alias", actor, OffsetDateTime.now());
			appendAudit(actor, "alias_added", "alias", targetId, Map.of("alias_key", proposedKey));
		} else if (!existingKey.getTagId().equals(targetId)) {
			throw new CanonicalCardTagKeyConflictException(proposedKey);
		}
		proposal.setStatus("merged");
		proposal.setMergedIntoTagId(target.getId());
		proposal.setReviewedBy(actor);
		proposal.setReviewedAt(OffsetDateTime.now());
		this.proposalRepository.save(proposal);
		appendAudit(actor, "proposal_merged", "proposal", proposalId,
				Map.of("merged_into_tag_id", targetId.toString()));
		return toProposalModel(proposal);
	}

	@Override
	@Transactional(readOnly = true)
	public CanonicalCardTagAssignmentSet findAssignments(Long cardId) {
		this.requireAdmin();
		final var card = this.cardRepository.findById(cardId).orElseThrow(() -> new CardNotFoundException(cardId));
		final List<CanonicalCardTagAssignmentEntity> entities = card.getOracleId() == null
				? this.assignmentRepository.findAllByFallbackCardIdOrderByTagId(cardId)
				: this.assignmentRepository.findAllByOracleIdOrderByTagId(card.getOracleId());
		return new CanonicalCardTagAssignmentSet(cardId, card.getOracleId(), toAssignmentModels(entities));
	}

	@Override
	@Transactional
	public CanonicalCardTagAssignment upsertAssignment(Long cardId, UUID tagId,
			CanonicalCardTagAssignmentData data, String actor) {
		this.requireAdmin();
		validateAssignmentData(data);
		final var card = this.cardRepository.findById(cardId).orElseThrow(() -> new CardNotFoundException(cardId));
		final CanonicalCardTagEntity tag = resolveActiveTag(tagId);
		final CanonicalCardTagAssignmentEntity assignment = card.getOracleId() == null
				? this.assignmentRepository.findByTagIdAndFallbackCardId(tag.getId(), cardId).orElseGet(
						CanonicalCardTagAssignmentEntity::new)
				: this.assignmentRepository.findByTagIdAndOracleId(tag.getId(), card.getOracleId()).orElseGet(
						CanonicalCardTagAssignmentEntity::new);
		final boolean isNew = assignment.getId() == null;
		final OffsetDateTime now = OffsetDateTime.now();
		if (isNew) {
			assignment.setId(UUID.randomUUID());
			assignment.setTagId(tag.getId());
			assignment.setOracleId(card.getOracleId());
			assignment.setFallbackCardId(card.getOracleId() == null ? cardId : null);
			assignment.setCreatedBy(actor);
			assignment.setCreatedAt(now);
		}
		final Map<String, Object> audit = new HashMap<>();
		if (!isNew) {
			audit.put("previous_intensity", assignment.getIntensity());
			audit.put("previous_confidence", assignment.getConfidence());
			audit.put("previous_source", assignment.getSource());
		}
		assignment.setIntensity(data.intensity());
		assignment.setConfidence(data.confidence());
		if (data.evidence() != null) {
			assignment.setEvidence(data.evidence().trim());
		}
		assignment.setSource("admin");
		assignment.setVocabularyVersion(tag.getVersion());
		assignment.setModelVersion(null);
		assignment.setPlaybookVersion(null);
		assignment.setLocked(true);
		assignment.setUpdatedBy(actor);
		assignment.setUpdatedAt(now);
		this.assignmentRepository.save(assignment);
		audit.put("tag_id", tag.getId().toString());
		audit.put("intensity", data.intensity());
		audit.put("confidence", data.confidence());
		appendAudit(actor, isNew ? "assignment_created" : "assignment_corrected", "assignment",
				assignment.getId(), audit);
		return toAssignmentModel(assignment, tag.getTagKey());
	}

	@Override
	@Transactional
	public void deleteAssignment(Long cardId, UUID tagId, String actor) {
		this.requireAdmin();
		final var card = this.cardRepository.findById(cardId).orElseThrow(() -> new CardNotFoundException(cardId));
		final CanonicalCardTagEntity tag = resolveActiveTag(tagId);
		final CanonicalCardTagAssignmentEntity assignment = card.getOracleId() == null
				? this.assignmentRepository.findByTagIdAndFallbackCardId(tag.getId(), cardId)
						.orElseThrow(() -> new CanonicalCardTagAssignmentNotFoundException(cardId, tagId.toString()))
				: this.assignmentRepository.findByTagIdAndOracleId(tag.getId(), card.getOracleId())
						.orElseThrow(() -> new CanonicalCardTagAssignmentNotFoundException(cardId, tagId.toString()));
		this.assignmentRepository.delete(assignment);
		appendAudit(actor, "assignment_deleted", "assignment", assignment.getId(),
				Map.of("tag_id", tag.getId().toString(), "card_id", cardId));
	}

	@Override
	@Transactional(readOnly = true)
	public Page<CanonicalCardTagAuditEvent> findAudit(UUID targetId, Pageable pageable) {
		this.requireAdmin();
		return targetId == null ? this.auditRepository.findAll(pageable).map(this::toAuditModel)
				: this.auditRepository.findAllByTargetIdOrderByCreatedAtDesc(targetId, pageable)
						.map(this::toAuditModel);
	}

	@Override
	@Transactional(readOnly = true)
	public List<PublicCanonicalCardTag> findPublicTags(Long cardId) {
		final var card = this.cardRepository.findById(cardId).orElseThrow(() -> new CardNotFoundException(cardId));
		final List<CanonicalCardTagAssignmentEntity> assignments = card.getOracleId() == null
				? this.assignmentRepository.findAllByFallbackCardIdOrderByTagId(cardId)
				: this.assignmentRepository.findAllByOracleIdOrderByTagId(card.getOracleId());
		if (assignments.isEmpty()) {
			return List.of();
		}
		final Map<UUID, CanonicalCardTagEntity> tags = new HashMap<>();
		this.tagRepository.findAllById(assignments.stream().map(CanonicalCardTagAssignmentEntity::getTagId).toList())
				.forEach(tag -> tags.put(tag.getId(), tag));
		final Map<UUID, String> primaryKeys = new HashMap<>();
		this.keyRepository.findAllByTagIdInAndKeyType(tags.keySet(), "primary")
				.forEach(key -> primaryKeys.put(key.getTagId(), key.getAliasKey()));
		return assignments.stream().map(assignment -> tags.get(assignment.getTagId()))
				.filter(tag -> tag != null && "active".equals(tag.getStatus()) && "effect".equals(tag.getFamily())
						&& "public".equals(tag.getVisibility()))
				.map(tag -> new PublicCanonicalCardTag(tag.getId(), primaryKeys.get(tag.getId()),
						tag.getLabel(), assignments.stream()
								.filter(assignment -> assignment.getTagId().equals(tag.getId()))
								.findFirst().orElseThrow().getIntensity()))
				.sorted(PUBLIC_ORDER)
				.toList();
	}

	private void requireAdmin() {
		if (!this.currentActorProvider.requireActor().admin()) {
			throw new ForbiddenOperationException("Only administrators can manage card tags");
		}
	}

	private List<CanonicalCardTagAssignment> toAssignmentModels(List<CanonicalCardTagAssignmentEntity> entities) {
		if (entities.isEmpty()) {
			return List.of();
		}
		final Map<UUID, CanonicalCardTagEntity> tags = new HashMap<>();
		this.tagRepository.findAllById(entities.stream().map(CanonicalCardTagAssignmentEntity::getTagId).toList())
				.forEach(tag -> tags.put(tag.getId(), tag));
		return entities.stream().map(entity -> {
			final CanonicalCardTagEntity tag = tags.get(entity.getTagId());
			return toAssignmentModel(entity, tag == null ? "" : tag.getTagKey());
		}).toList();
	}

	private CanonicalCardTagAssignment toAssignmentModel(CanonicalCardTagAssignmentEntity entity, String tagKey) {
		return new CanonicalCardTagAssignment(entity.getId(), entity.getTagId(), tagKey, entity.getIntensity(),
				entity.getConfidence(), entity.getSource(), entity.getEvidence(), entity.getVocabularyVersion(),
				entity.getModelVersion(), entity.getPlaybookVersion(), entity.isLocked(), entity.getCreatedBy(),
				entity.getUpdatedBy(), entity.getCreatedAt(), entity.getUpdatedAt());
	}

	private CanonicalCardTag toModel(CanonicalCardTagEntity entity) {
		final List<CanonicalCardTagKeyEntity> keys = this.keyRepository.findAllByTagId(entity.getId());
		final List<String> aliases = keys.stream().filter(key -> "alias".equals(key.getKeyType()))
				.map(CanonicalCardTagKeyEntity::getAliasKey).sorted().toList();
		return new CanonicalCardTag(entity.getId(), entity.getTagKey(), entity.getLabel(),
				entity.getDefinition(), entity.getFamily(), entity.getVisibility(), entity.getStatus(),
				entity.getMergedIntoId(), aliases, entity.getVersion(), entity.getCreatedBy(), entity.getUpdatedBy(),
				entity.getCreatedAt(), entity.getUpdatedAt());
	}

	private CanonicalCardTagProposal toProposalModel(CanonicalCardTagProposalEntity entity) {
		return new CanonicalCardTagProposal(entity.getId(), entity.getProposedKey(), entity.getLabel(),
				entity.getDefinition(), entity.getFamily(), entity.getVisibility(),
				entity.getStatus(), entity.getCreatedBy(), entity.getReviewedBy(), entity.getMergedIntoTagId(),
				entity.getReviewNote(), entity.getCreatedAt(), entity.getReviewedAt());
	}

	private CanonicalCardTagAuditEvent toAuditModel(CanonicalCardTagAuditEntity entity) {
		return new CanonicalCardTagAuditEvent(entity.getId(), entity.getActor(), entity.getAction(),
				entity.getTargetType(), entity.getTargetId(), entity.getDetails(), entity.getCreatedAt());
	}

	private CanonicalCardTagEntity findTagEntity(UUID id) {
		return this.tagRepository.findById(id).orElseThrow(() -> new CanonicalCardTagNotFoundException(id));
	}

	private CanonicalCardTagEntity requireActiveTag(UUID id) {
		final CanonicalCardTagEntity entity = findTagEntity(id);
		if (!"active".equals(entity.getStatus())) {
			throw new CanonicalCardTagConflictException("Canonical tag is merged and cannot be changed");
		}
		return entity;
	}

	private CanonicalCardTagEntity resolveActiveTag(UUID id) {
		CanonicalCardTagEntity entity = findTagEntity(id);
		final Set<UUID> visited = new HashSet<>();
		while ("merged".equals(entity.getStatus())) {
			if (!visited.add(entity.getId()) || entity.getMergedIntoId() == null) {
				throw new CanonicalCardTagConflictException("Canonical tag merge chain is invalid");
			}
			entity = findTagEntity(entity.getMergedIntoId());
		}
		return entity;
	}

	private CanonicalCardTagProposalEntity requirePendingProposal(UUID id) {
		final CanonicalCardTagProposalEntity proposal = this.proposalRepository.findById(id)
				.orElseThrow(() -> new CanonicalCardTagProposalNotFoundException(id));
		if (!"pending".equals(proposal.getStatus())) {
			throw new CanonicalCardTagConflictException("Only pending proposals can be reviewed");
		}
		return proposal;
	}

	private void mergeAssignment(CanonicalCardTagAssignmentEntity source, UUID targetId, String actor) {
		final CanonicalCardTagAssignmentEntity target = source.getOracleId() == null
				? this.assignmentRepository.findByTagIdAndFallbackCardId(targetId, source.getFallbackCardId())
						.orElse(null)
				: this.assignmentRepository.findByTagIdAndOracleId(targetId, source.getOracleId()).orElse(null);
		if (target == null) {
			source.setTagId(targetId);
			source.setUpdatedBy(actor);
			source.setUpdatedAt(OffsetDateTime.now());
			this.assignmentRepository.save(source);
		} else {
			if (source.isLocked() && !target.isLocked()) {
				target.setIntensity(source.getIntensity());
				target.setConfidence(source.getConfidence());
				target.setSource(source.getSource());
				target.setEvidence(source.getEvidence());
				target.setVocabularyVersion(source.getVocabularyVersion());
				target.setModelVersion(source.getModelVersion());
				target.setPlaybookVersion(source.getPlaybookVersion());
				target.setLocked(true);
				target.setUpdatedBy(actor);
				target.setUpdatedAt(OffsetDateTime.now());
				this.assignmentRepository.save(target);
			}
			this.assignmentRepository.delete(source);
		}
	}

	private void ensureKeysAvailable(List<String> keys, Set<String> ownKeys) {
		for (String key : keys) {
			if (!ownKeys.contains(key) && this.keyRepository.existsById(key)) {
				throw new CanonicalCardTagKeyConflictException(key);
			}
		}
	}

	private void saveKey(UUID tagId, String key, String type, String actor, OffsetDateTime createdAt) {
		final CanonicalCardTagKeyEntity entity = new CanonicalCardTagKeyEntity();
		entity.setAliasKey(key);
		entity.setTagId(tagId);
		entity.setKeyType(type);
		entity.setCreatedBy(actor);
		entity.setCreatedAt(createdAt);
		this.keyRepository.save(entity);
	}

	private void appendAudit(String actor, String action, String targetType, UUID targetId,
			Map<String, Object> details) {
		final CanonicalCardTagAuditEntity entity = new CanonicalCardTagAuditEntity();
		entity.setId(UUID.randomUUID());
		entity.setActor(actor == null || actor.isBlank() ? "system" : actor);
		entity.setAction(action);
		entity.setTargetType(targetType);
		entity.setTargetId(targetId);
		entity.setDetails(details);
		entity.setCreatedAt(OffsetDateTime.now());
		this.auditRepository.save(entity);
	}

	private static void validateTagData(CanonicalCardTagData data) {
		if (data == null) {
			throw new InvalidCanonicalCardTagException("Tag data is required");
		}
		normalizeKey(data.tagKey());
		validateText(data.label(), "label", 200);
		validateText(data.definition(), "definition", 4000);
		validateValue(data.family(), FAMILIES, "family");
		validateValue(data.visibility(), VISIBILITIES, "visibility");
	}

	private static void validateProposalData(CanonicalCardTagProposalData data) {
		if (data == null) {
			throw new InvalidCanonicalCardTagException("Proposal data is required");
		}
		normalizeKey(data.proposedKey());
		validateText(data.label(), "label", 200);
		validateText(data.definition(), "definition", 4000);
		validateValue(data.family(), FAMILIES, "family");
		validateValue(data.visibility(), VISIBILITIES, "visibility");
	}

	private static void validateAssignmentData(CanonicalCardTagAssignmentData data) {
		if (data == null) {
			throw new InvalidCanonicalCardTagException("Assignment data is required");
		}
		validateValue(data.intensity(), INTENSITIES, "intensity");
		validateValue(data.confidence(), CONFIDENCES, "confidence");
		if (data.evidence() != null && data.evidence().length() > 4000) {
			throw new InvalidCanonicalCardTagException("Evidence must be at most 4000 characters");
		}
	}

	private static void validateText(String value, String field, int maximum) {
		if (value == null || value.isBlank() || value.trim().length() > maximum) {
			throw new InvalidCanonicalCardTagException(field + " is required and must be at most " + maximum
					+ " characters");
		}
	}

	private static void validateValue(String value, Set<String> allowed, String field) {
		if (value == null || !allowed.contains(value)) {
			throw new InvalidCanonicalCardTagException("Invalid " + field);
		}
	}

	private static void validateOptional(String value, Set<String> allowed, String field) {
		if (value != null && !value.isBlank() && !allowed.contains(value)) {
			throw new InvalidCanonicalCardTagException("Invalid " + field);
		}
	}

	private static String normalizeKey(String key) {
		if (key == null) {
			throw new InvalidCanonicalCardTagException("Tag key is required");
		}
		final String normalized = key.trim().toLowerCase(Locale.ROOT);
		if (normalized.length() > 100 || !KEY_PATTERN.matcher(normalized).matches()) {
			throw new InvalidCanonicalCardTagException("Tag key must be a lowercase slug");
		}
		return normalized;
	}

	private static List<String> normalizeAliases(List<String> aliases, String primary) {
		if (aliases == null) {
			return List.of();
		}
		if (aliases.size() > 50) {
			throw new InvalidCanonicalCardTagException("Aliases must contain at most 50 keys");
		}
		final List<String> normalized = aliases.stream().map(CanonicalCardTagServiceImpl::normalizeKey).distinct()
				.toList();
		if (normalized.contains(primary) || normalized.size() != aliases.size()) {
			throw new InvalidCanonicalCardTagException("Aliases must be unique and cannot equal the primary key");
		}
		return normalized;
	}

	private static List<String> concat(String primary, List<String> aliases) {
		final List<String> keys = new ArrayList<>(aliases.size() + 1);
		keys.add(primary);
		keys.addAll(aliases);
		return keys;
	}

	private static String escapeLike(String query) {
		return "%" + query.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
	}
}
