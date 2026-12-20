package com.deckbuilder.mtgdeckbuilder.contract;

import com.deckbuilder.apigenerator.openapi.api.AdminApi;
import com.deckbuilder.apigenerator.openapi.api.model.CanonicalCardTagAssignmentDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CanonicalCardTagAssignmentListResponseDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CanonicalCardTagAssignmentRequestDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CanonicalTagAliasRequestDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CanonicalTagAuditListResponseDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CanonicalTagDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CanonicalTagListResponseDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CanonicalTagMergeRequestDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CanonicalTagProposalDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CanonicalTagProposalListResponseDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CanonicalTagProposalRequestDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CanonicalTagRequestDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CanonicalTagReviewRequestDTO;
import com.deckbuilder.mtgdeckbuilder.application.CanonicalCardTagService;
import com.deckbuilder.mtgdeckbuilder.contract.mapper.CanonicalCardTagMapper;
import com.deckbuilder.mtgdeckbuilder.infrastructure.config.PaginationConfig;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidCanonicalCardTagException;
import com.deckbuilder.mtgdeckbuilder.model.CanonicalCardTagAssignmentData;
import com.deckbuilder.mtgdeckbuilder.model.CanonicalCardTagData;
import com.deckbuilder.mtgdeckbuilder.model.CanonicalCardTagProposalData;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class CanonicalCardTagAdminController implements AdminApi {

	private final CanonicalCardTagService service;
	private final CanonicalCardTagMapper mapper;
	private final PaginationConfig pagination;

	@Override
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<CanonicalTagListResponseDTO> listCanonicalCardTags(
			@RequestParam(name = "q", required = false) String q,
			@RequestParam(name = "family", required = false) String family,
			@RequestParam(name = "visibility", required = false) String visibility,
			@RequestParam(name = "status", required = false) String status,
			@RequestParam(name = "pagesize", required = false) Integer pagesize,
			@RequestParam(name = "pagenumber", required = false) Integer pagenumber) {
		final int size = this.pagination.validatePageSize(pagesize);
		final int page = this.pagination.validatePageNumber(pagenumber);
		final var results = this.service.findTags(q, lower(family), lower(visibility), lower(status),
				PageRequest.of(page, size));
		return ResponseEntity.ok(this.mapper.toTagList(results));
	}

	@Override
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<CanonicalTagDTO> createCanonicalCardTag(
			@Valid CanonicalTagRequestDTO canonicalTagRequestDTO) {
		return ResponseEntity.status(HttpStatus.CREATED).body(this.mapper.toDto(
				this.service.createTag(toTagData(canonicalTagRequestDTO), actor())));
	}

	@Override
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<CanonicalTagDTO> getCanonicalCardTag(String tag_id) {
		return ResponseEntity.ok(this.mapper.toDto(this.service.findTag(parseUuid(tag_id))));
	}

	@Override
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<CanonicalTagDTO> updateCanonicalCardTag(String tag_id,
			@Valid CanonicalTagRequestDTO canonicalTagRequestDTO) {
		return ResponseEntity.ok(this.mapper.toDto(this.service.updateTag(parseUuid(tag_id),
				toTagData(canonicalTagRequestDTO), actor())));
	}

	@Override
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<CanonicalTagDTO> addCanonicalCardTagAlias(String tag_id,
			@Valid CanonicalTagAliasRequestDTO canonicalTagAliasRequestDTO) {
		return ResponseEntity.status(HttpStatus.CREATED).body(this.mapper.toDto(this.service.addAlias(
				parseUuid(tag_id), canonicalTagAliasRequestDTO.getAlias_key(), actor())));
	}

	@Override
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<Void> removeCanonicalCardTagAlias(String tag_id, String alias_key) {
		this.service.removeAlias(parseUuid(tag_id), alias_key, actor());
		return ResponseEntity.noContent().build();
	}

	@Override
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<CanonicalTagDTO> mergeCanonicalCardTag(String tag_id,
			@Valid CanonicalTagMergeRequestDTO canonicalTagMergeRequestDTO) {
		return ResponseEntity.ok(this.mapper.toDto(this.service.mergeTag(parseUuid(tag_id),
				parseUuid(canonicalTagMergeRequestDTO.getTarget_tag_id()), actor())));
	}

	@Override
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<CanonicalTagProposalListResponseDTO> listCanonicalCardTagProposals(
			@RequestParam(name = "status", required = false) String status,
			@RequestParam(name = "pagesize", required = false) Integer pagesize,
			@RequestParam(name = "pagenumber", required = false) Integer pagenumber) {
		final int size = this.pagination.validatePageSize(pagesize);
		final int page = this.pagination.validatePageNumber(pagenumber);
		final var results = this.service.findProposals(lower(status), PageRequest.of(page, size));
		return ResponseEntity.ok(this.mapper.toProposalList(results));
	}

	@Override
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<CanonicalTagProposalDTO> createCanonicalCardTagProposal(
			@Valid CanonicalTagProposalRequestDTO canonicalTagProposalRequestDTO) {
		return ResponseEntity.status(HttpStatus.CREATED).body(this.mapper.toDto(
				this.service.createProposal(toProposalData(canonicalTagProposalRequestDTO), actor())));
	}

	@Override
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<CanonicalTagDTO> approveCanonicalCardTagProposal(String proposal_id) {
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(this.mapper.toDto(this.service.approveProposal(parseUuid(proposal_id), actor())));
	}

	@Override
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<CanonicalTagProposalDTO> rejectCanonicalCardTagProposal(String proposal_id,
			@Valid CanonicalTagReviewRequestDTO canonicalTagReviewRequestDTO) {
		return ResponseEntity.ok(this.mapper.toDto(this.service.rejectProposal(parseUuid(proposal_id),
				canonicalTagReviewRequestDTO.getReview_note(), actor())));
	}

	@Override
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<CanonicalTagProposalDTO> mergeCanonicalCardTagProposal(String proposal_id,
			@Valid CanonicalTagMergeRequestDTO canonicalTagMergeRequestDTO) {
		return ResponseEntity.ok(this.mapper.toDto(this.service.mergeProposal(parseUuid(proposal_id),
				parseUuid(canonicalTagMergeRequestDTO.getTarget_tag_id()), actor())));
	}

	@Override
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<CanonicalCardTagAssignmentListResponseDTO> getCanonicalCardTagAssignments(Integer card_id) {
		return ResponseEntity.ok(this.mapper.toAssignmentSet(this.service.findAssignments(card_id.longValue())));
	}

	@Override
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<CanonicalCardTagAssignmentDTO> upsertCanonicalCardTagAssignment(Integer card_id,
			String tag_id, @Valid CanonicalCardTagAssignmentRequestDTO canonicalCardTagAssignmentRequestDTO) {
		final var data = new CanonicalCardTagAssignmentData(
				canonicalCardTagAssignmentRequestDTO.getIntensity().getValue(),
				canonicalCardTagAssignmentRequestDTO.getConfidence().getValue(),
				canonicalCardTagAssignmentRequestDTO.getEvidence());
		return ResponseEntity.ok(this.mapper.toDto(this.service.upsertAssignment(card_id.longValue(),
				parseUuid(tag_id), data, actor())));
	}

	@Override
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<Void> deleteCanonicalCardTagAssignment(Integer card_id, String tag_id) {
		this.service.deleteAssignment(card_id.longValue(), parseUuid(tag_id), actor());
		return ResponseEntity.noContent().build();
	}

	@Override
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<CanonicalTagAuditListResponseDTO> listCanonicalCardTagAudit(
			@RequestParam(name = "target_id", required = false) String target_id,
			@RequestParam(name = "pagesize", required = false) Integer pagesize,
			@RequestParam(name = "pagenumber", required = false) Integer pagenumber) {
		final int size = this.pagination.validatePageSize(pagesize);
		final int page = this.pagination.validatePageNumber(pagenumber);
		final var results = this.service.findAudit(target_id == null ? null : parseUuid(target_id),
				PageRequest.of(page, size));
		return ResponseEntity.ok(this.mapper.toAuditList(results));
	}

	private static CanonicalCardTagData toTagData(CanonicalTagRequestDTO dto) {
		return new CanonicalCardTagData(dto.getTag_key(), dto.getLabel_es(), dto.getLabel_en(), dto.getDefinition(),
				dto.getFamily().getValue(), dto.getVisibility().getValue(), dto.getAliases());
	}

	private static CanonicalCardTagProposalData toProposalData(CanonicalTagProposalRequestDTO dto) {
		return new CanonicalCardTagProposalData(dto.getProposed_key(), dto.getLabel_es(), dto.getLabel_en(),
				dto.getDefinition(), dto.getFamily().getValue(), dto.getVisibility().getValue());
	}

	private static String actor() {
		final var authentication = SecurityContextHolder.getContext().getAuthentication();
		return authentication == null ? "unknown" : authentication.getName();
	}

	private static UUID parseUuid(String value) {
		try {
			return UUID.fromString(value);
		} catch (IllegalArgumentException ex) {
			throw new InvalidCanonicalCardTagException("Identifier must be a UUID");
		}
	}

	private static String lower(String value) {
		return value == null ? null : value.trim().toLowerCase(java.util.Locale.ROOT);
	}
}
