package com.deckbuilder.mtgdeckbuilder.contract.mapper;

import com.deckbuilder.apigenerator.openapi.api.model.CanonicalCardTagAssignmentDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CanonicalCardTagAssignmentListResponseDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CanonicalTagAuditEventDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CanonicalTagAuditListResponseDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CanonicalTagDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CanonicalTagListResponseDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CanonicalTagProposalDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CanonicalTagProposalListResponseDTO;
import com.deckbuilder.apigenerator.openapi.api.model.PageInfoDTO;
import com.deckbuilder.apigenerator.openapi.api.model.PublicCanonicalCardTagDTO;
import com.deckbuilder.mtgdeckbuilder.infrastructure.config.PaginationConfig;
import com.deckbuilder.mtgdeckbuilder.model.CanonicalCardTag;
import com.deckbuilder.mtgdeckbuilder.model.CanonicalCardTagAssignment;
import com.deckbuilder.mtgdeckbuilder.model.CanonicalCardTagAssignmentSet;
import com.deckbuilder.mtgdeckbuilder.model.CanonicalCardTagAuditEvent;
import com.deckbuilder.mtgdeckbuilder.model.CanonicalCardTagProposal;
import com.deckbuilder.mtgdeckbuilder.model.PublicCanonicalCardTag;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;

@Component
public class CanonicalCardTagMapper {

	public CanonicalTagDTO toDto(CanonicalCardTag tag) {
		return CanonicalTagDTO.builder()
				.id(tag.id().toString())
				.tag_key(tag.tagKey())
				.label_es(tag.labelEs())
				.label_en(tag.labelEn())
				.definition(tag.definition())
				.family(CanonicalTagDTO.Family.valueOf(tag.family().toUpperCase(Locale.ROOT)))
				.visibility(CanonicalTagDTO.Visibility.valueOf(tag.visibility().toUpperCase(Locale.ROOT)))
				.status(CanonicalTagDTO.Status.valueOf(tag.status().toUpperCase(Locale.ROOT)))
				.merged_into_id(tag.mergedIntoId() == null ? null : tag.mergedIntoId().toString())
				.aliases(tag.aliases())
				.version(Math.toIntExact(tag.version()))
				.created_by(tag.createdBy())
				.updated_by(tag.updatedBy())
				.created_at(localDateTime(tag.createdAt()))
				.updated_at(localDateTime(tag.updatedAt()))
				.build();
	}

	public CanonicalTagListResponseDTO toTagList(Page<CanonicalCardTag> tags) {
		return CanonicalTagListResponseDTO.builder()
				.items(tags.getContent().stream().map(this::toDto).toList())
				.total_count(Math.toIntExact(tags.getTotalElements()))
				.page_info(pageInfo(tags))
				.build();
	}

	public CanonicalTagProposalDTO toDto(CanonicalCardTagProposal proposal) {
		return CanonicalTagProposalDTO.builder()
				.id(proposal.id().toString())
				.proposed_key(proposal.proposedKey())
				.label_es(proposal.labelEs())
				.label_en(proposal.labelEn())
				.definition(proposal.definition())
				.family(CanonicalTagProposalDTO.Family.valueOf(proposal.family().toUpperCase(Locale.ROOT)))
				.visibility(CanonicalTagProposalDTO.Visibility.valueOf(proposal.visibility().toUpperCase(Locale.ROOT)))
				.status(CanonicalTagProposalDTO.Status.valueOf(proposal.status().toUpperCase(Locale.ROOT)))
				.created_by(proposal.createdBy())
				.reviewed_by(proposal.reviewedBy())
				.merged_into_tag_id(proposal.mergedIntoTagId() == null ? null : proposal.mergedIntoTagId().toString())
				.review_note(proposal.reviewNote())
				.created_at(localDateTime(proposal.createdAt()))
				.reviewed_at(localDateTime(proposal.reviewedAt()))
				.build();
	}

	public CanonicalTagProposalListResponseDTO toProposalList(Page<CanonicalCardTagProposal> proposals) {
		return CanonicalTagProposalListResponseDTO.builder()
				.items(proposals.getContent().stream().map(this::toDto).toList())
				.total_count(Math.toIntExact(proposals.getTotalElements()))
				.page_info(pageInfo(proposals))
				.build();
	}

	public CanonicalCardTagAssignmentDTO toDto(CanonicalCardTagAssignment assignment) {
		return CanonicalCardTagAssignmentDTO.builder()
				.assignment_id(assignment.assignmentId().toString())
				.tag_id(assignment.tagId().toString())
				.tag_key(assignment.tagKey())
				.intensity(CanonicalCardTagAssignmentDTO.Intensity.valueOf(
						assignment.intensity().toUpperCase(Locale.ROOT)))
				.confidence(CanonicalCardTagAssignmentDTO.Confidence.valueOf(
						assignment.confidence().toUpperCase(Locale.ROOT)))
				.source(CanonicalCardTagAssignmentDTO.Source.valueOf(assignment.source().toUpperCase(Locale.ROOT)))
				.evidence(assignment.evidence())
				.vocabulary_version(Math.toIntExact(assignment.vocabularyVersion()))
				.model_version(assignment.modelVersion())
				.playbook_version(assignment.playbookVersion())
				.is_locked(assignment.locked())
				.created_by(assignment.createdBy())
				.updated_by(assignment.updatedBy())
				.created_at(localDateTime(assignment.createdAt()))
				.updated_at(localDateTime(assignment.updatedAt()))
				.build();
	}

	public CanonicalCardTagAssignmentListResponseDTO toAssignmentSet(CanonicalCardTagAssignmentSet assignmentSet) {
		return CanonicalCardTagAssignmentListResponseDTO.builder()
				.card_id(Math.toIntExact(assignmentSet.cardId()))
				.oracle_id(assignmentSet.oracleId() == null ? null : assignmentSet.oracleId().toString())
				.assignments(assignmentSet.assignments().stream().map(this::toDto).toList())
				.build();
	}

	public CanonicalTagAuditEventDTO toDto(CanonicalCardTagAuditEvent event) {
		return CanonicalTagAuditEventDTO.builder()
				.id(event.id().toString())
				.actor(event.actor())
				.action(event.action())
				.target_type(CanonicalTagAuditEventDTO.Target_type.valueOf(
						event.targetType().toUpperCase(Locale.ROOT)))
				.target_id(event.targetId().toString())
				.details(event.details())
				.created_at(localDateTime(event.createdAt()))
				.build();
	}

	public CanonicalTagAuditListResponseDTO toAuditList(Page<CanonicalCardTagAuditEvent> events) {
		return CanonicalTagAuditListResponseDTO.builder()
				.items(events.getContent().stream().map(this::toDto).toList())
				.total_count(Math.toIntExact(events.getTotalElements()))
				.page_info(pageInfo(events))
				.build();
	}

	public List<PublicCanonicalCardTagDTO> toPublicDtos(List<PublicCanonicalCardTag> tags) {
		return tags.stream().map(tag -> PublicCanonicalCardTagDTO.builder()
				.tag_id(tag.tagId().toString())
				.key(tag.key())
				.label_es(tag.labelEs())
				.label_en(tag.labelEn())
				.intensity(PublicCanonicalCardTagDTO.Intensity.valueOf(tag.intensity().toUpperCase(Locale.ROOT)))
				.build()).toList();
	}

	private static PageInfoDTO pageInfo(Page<?> page) {
		return PaginationConfig.pageInfo(page.getNumber(), page.getSize(), Math.toIntExact(page.getTotalElements()));
	}

	private static java.time.LocalDateTime localDateTime(OffsetDateTime value) {
		return value == null ? null : value.toLocalDateTime();
	}
}
