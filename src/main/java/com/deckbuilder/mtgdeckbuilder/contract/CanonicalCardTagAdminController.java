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
import com.deckbuilder.apigenerator.openapi.api.model.TaggerEvidenceDTO;
import com.deckbuilder.apigenerator.openapi.api.model.TaggerEvidenceListResponseDTO;
import com.deckbuilder.apigenerator.openapi.api.model.TaggerMappingDTO;
import com.deckbuilder.apigenerator.openapi.api.model.TaggerMappingListResponseDTO;
import com.deckbuilder.apigenerator.openapi.api.model.TaggerTagDTO;
import com.deckbuilder.apigenerator.openapi.api.model.TaggerTagListResponseDTO;
import com.deckbuilder.apigenerator.openapi.api.model.TaggingRecommendationDTO;
import com.deckbuilder.apigenerator.openapi.api.model.TaggingRecommendationListResponseDTO;
import com.deckbuilder.apigenerator.openapi.api.model.TaggingReviewRequestDTO;
import com.deckbuilder.apigenerator.openapi.api.model.TaggingRunDTO;
import com.deckbuilder.apigenerator.openapi.api.model.TaggingRunItemListResponseDTO;
import com.deckbuilder.apigenerator.openapi.api.model.TaggingRunListResponseDTO;
import com.deckbuilder.apigenerator.openapi.api.model.TaggingVocabularyGapListResponseDTO;
import com.deckbuilder.mtgdeckbuilder.application.CanonicalCardTagService;
import com.deckbuilder.mtgdeckbuilder.application.TaggerEvidenceService;
import com.deckbuilder.mtgdeckbuilder.application.tagging.TaggingReviewService;
import com.deckbuilder.mtgdeckbuilder.contract.mapper.CanonicalCardTagMapper;
import com.deckbuilder.mtgdeckbuilder.contract.mapper.TaggingReviewMapper;
import com.deckbuilder.mtgdeckbuilder.infrastructure.config.PaginationConfig;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidCanonicalCardTagException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidTaggingReviewRequestException;
import com.deckbuilder.mtgdeckbuilder.model.CanonicalCardTagAssignmentData;
import com.deckbuilder.mtgdeckbuilder.model.CanonicalCardTagData;
import com.deckbuilder.mtgdeckbuilder.model.CanonicalCardTagProposalData;
import com.deckbuilder.mtgdeckbuilder.model.TaggerEvidence;
import com.deckbuilder.mtgdeckbuilder.model.TaggerMapping;
import com.deckbuilder.mtgdeckbuilder.model.TaggerTag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.data.domain.Page;

import java.util.UUID;

@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@RequiredArgsConstructor
public class CanonicalCardTagAdminController implements AdminApi {

	private final CanonicalCardTagService service;
	private final TaggerEvidenceService taggerEvidenceService;
	private final CanonicalCardTagMapper mapper;
	private final TaggingReviewService taggingReviewService;
	private final TaggingReviewMapper taggingReviewMapper;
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

	@Override
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<TaggingRecommendationListResponseDTO> listTaggingRecommendations(
			@RequestParam(name = "status", required = false) String status,
			@RequestParam(name = "confidence", required = false) String confidence,
			@RequestParam(name = "tag_id", required = false) String tag_id,
			@RequestParam(name = "oracle_id", required = false) String oracle_id,
			@RequestParam(name = "run_id", required = false) String run_id,
			@RequestParam(name = "pagesize", required = false) Integer pagesize,
			@RequestParam(name = "pagenumber", required = false) Integer pagenumber) {
		return ResponseEntity.ok(this.taggingReviewMapper.toRecommendationList(
				this.taggingReviewService.findRecommendations(lower(status), lower(confidence),
						parseTaggingUuid(tag_id), parseTaggingUuid(oracle_id), parseTaggingUuid(run_id),
						PageRequest.of(this.pagination.validatePageNumber(pagenumber),
								this.pagination.validatePageSize(pagesize)))));
	}

	@Override
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<TaggingRecommendationDTO> getTaggingRecommendation(
			@org.springframework.web.bind.annotation.PathVariable("recommendation_id") String recommendation_id) {
		return ResponseEntity.ok(this.taggingReviewMapper.toDto(
				this.taggingReviewService.findRecommendation(parseTaggingUuid(recommendation_id))));
	}

	@Override
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<TaggingRecommendationDTO> approveTaggingRecommendation(
			@org.springframework.web.bind.annotation.PathVariable("recommendation_id") String recommendation_id) {
		return ResponseEntity.ok(this.taggingReviewMapper.toDto(
				this.taggingReviewService.approve(parseTaggingUuid(recommendation_id), actor())));
	}

	@Override
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<TaggingRecommendationDTO> rejectTaggingRecommendation(
			@org.springframework.web.bind.annotation.PathVariable("recommendation_id") String recommendation_id,
			@Valid @org.springframework.web.bind.annotation.RequestBody(required = false)
					TaggingReviewRequestDTO taggingReviewRequestDTO) {
		return ResponseEntity.ok(this.taggingReviewMapper.toDto(this.taggingReviewService.reject(
				parseTaggingUuid(recommendation_id),
				taggingReviewRequestDTO == null ? null : taggingReviewRequestDTO.getReview_note(), actor())));
	}

	@Override
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<TaggingRunListResponseDTO> listTaggingRuns(
			@RequestParam(name = "status", required = false) String status,
			@RequestParam(name = "mode", required = false) String mode,
			@RequestParam(name = "pagesize", required = false) Integer pagesize,
			@RequestParam(name = "pagenumber", required = false) Integer pagenumber) {
		return ResponseEntity.ok(this.taggingReviewMapper.toRunList(this.taggingReviewService.findRuns(
				lower(status), lower(mode), PageRequest.of(this.pagination.validatePageNumber(pagenumber),
						this.pagination.validatePageSize(pagesize)))));
	}

	@Override
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<TaggingRunDTO> getTaggingRun(
			@org.springframework.web.bind.annotation.PathVariable("run_id") String run_id) {
		return ResponseEntity.ok(this.taggingReviewMapper.toDto(
				this.taggingReviewService.findRun(parseTaggingUuid(run_id))));
	}

	@Override
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<TaggingRunItemListResponseDTO> listTaggingRunItems(
			@RequestParam(name = "outcome", required = false) String outcome,
			@RequestParam(name = "pagesize", required = false) Integer pagesize,
			@RequestParam(name = "pagenumber", required = false) Integer pagenumber,
			@org.springframework.web.bind.annotation.PathVariable("run_id") String run_id) {
		return ResponseEntity.ok(this.taggingReviewMapper.toRunItemList(this.taggingReviewService.findRunItems(
				parseTaggingUuid(run_id), lower(outcome), PageRequest.of(this.pagination.validatePageNumber(pagenumber),
						this.pagination.validatePageSize(pagesize)))));
	}

	@Override
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<TaggingVocabularyGapListResponseDTO> listTaggingVocabularyGaps(
			@RequestParam(name = "run_id", required = false) String run_id,
			@RequestParam(name = "oracle_id", required = false) String oracle_id,
			@RequestParam(name = "pagesize", required = false) Integer pagesize,
			@RequestParam(name = "pagenumber", required = false) Integer pagenumber) {
		return ResponseEntity.ok(this.taggingReviewMapper.toGapList(this.taggingReviewService.findVocabularyGaps(
				parseTaggingUuid(run_id), parseTaggingUuid(oracle_id),
				PageRequest.of(this.pagination.validatePageNumber(pagenumber),
						this.pagination.validatePageSize(pagesize)))));
	}

	@Override
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<TaggerTagListResponseDTO> listTaggerTags(
			@RequestParam(name = "q", required = false) String q,
			@RequestParam(name = "pagesize", required = false) Integer pagesize,
			@RequestParam(name = "pagenumber", required = false) Integer pagenumber) {
		final Page<TaggerTag> results = this.taggerEvidenceService.findLatestTags(q,
				PageRequest.of(this.pagination.validatePageNumber(pagenumber),
						this.pagination.validatePageSize(pagesize)));
		return ResponseEntity.ok(TaggerTagListResponseDTO.builder()
				.items(results.getContent().stream().map(CanonicalCardTagAdminController::toDto).toList())
				.total_count(Math.toIntExact(results.getTotalElements()))
				.page_info(PaginationConfig.pageInfo(results.getNumber(), results.getSize(),
						Math.toIntExact(results.getTotalElements())))
				.build());
	}

	@Override
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<TaggerEvidenceListResponseDTO> listTaggerEvidence(String tagger_tag_id,
			@RequestParam(name = "oracle_id", required = false) String oracle_id,
			@RequestParam(name = "version", required = false) Integer version,
			@RequestParam(name = "pagesize", required = false) Integer pagesize,
			@RequestParam(name = "pagenumber", required = false) Integer pagenumber) {
		final Page<TaggerEvidence> results = this.taggerEvidenceService.findEvidence(parseUuid(tagger_tag_id),
				oracle_id == null ? null : parseUuid(oracle_id), version == null ? null : version.longValue(),
				PageRequest.of(this.pagination.validatePageNumber(pagenumber),
						this.pagination.validatePageSize(pagesize)));
		return ResponseEntity.ok(TaggerEvidenceListResponseDTO.builder()
				.items(results.getContent().stream().map(CanonicalCardTagAdminController::toDto).toList())
				.total_count(Math.toIntExact(results.getTotalElements()))
				.page_info(PaginationConfig.pageInfo(results.getNumber(), results.getSize(),
						Math.toIntExact(results.getTotalElements())))
				.build());
	}

	@Override
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<TaggerMappingListResponseDTO> listTaggerCanonicalMappings(String tagger_tag_id,
			@RequestParam(name = "pagesize", required = false) Integer pagesize,
			@RequestParam(name = "pagenumber", required = false) Integer pagenumber) {
		final Page<TaggerMapping> results = this.taggerEvidenceService.findMappings(parseUuid(tagger_tag_id),
				PageRequest.of(this.pagination.validatePageNumber(pagenumber),
						this.pagination.validatePageSize(pagesize)));
		return ResponseEntity.ok(TaggerMappingListResponseDTO.builder()
				.items(results.getContent().stream().map(CanonicalCardTagAdminController::toDto).toList())
				.total_count(Math.toIntExact(results.getTotalElements()))
				.page_info(PaginationConfig.pageInfo(results.getNumber(), results.getSize(),
						Math.toIntExact(results.getTotalElements())))
				.build());
	}

	@Override
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<TaggerMappingDTO> upsertTaggerCanonicalMapping(String tagger_tag_id,
			String canonical_tag_id) {
		return ResponseEntity.ok(toDto(this.taggerEvidenceService.upsertMapping(parseUuid(tagger_tag_id),
				parseUuid(canonical_tag_id), actor())));
	}

	@Override
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<Void> revokeTaggerCanonicalMapping(String tagger_tag_id, String canonical_tag_id) {
		this.taggerEvidenceService.revokeMapping(parseUuid(tagger_tag_id), parseUuid(canonical_tag_id), actor());
		return ResponseEntity.noContent().build();
	}

	private static CanonicalCardTagData toTagData(CanonicalTagRequestDTO dto) {
		return new CanonicalCardTagData(dto.getTag_key(), dto.getLabel(), dto.getDefinition(),
				dto.getFamily().getValue(), dto.getVisibility().getValue(), dto.getAliases());
	}

	private static CanonicalCardTagProposalData toProposalData(CanonicalTagProposalRequestDTO dto) {
		return new CanonicalCardTagProposalData(dto.getProposed_key(), dto.getLabel(),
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

	private static UUID parseTaggingUuid(String value) {
		if (value == null) {
			return null;
		}
		try {
			return UUID.fromString(value);
		} catch (IllegalArgumentException ex) {
			throw new InvalidTaggingReviewRequestException("Identifier must be a UUID");
		}
	}

	private static String lower(String value) {
		return value == null ? null : value.trim().toLowerCase(java.util.Locale.ROOT);
	}

	private static TaggerTagDTO toDto(TaggerTag tag) {
		return TaggerTagDTO.builder()
				.tagger_tag_id(tag.taggerTagId().toString())
				.version(Math.toIntExact(tag.version()))
				.slug(tag.slug())
				.label(tag.label())
				.uri(tag.uri())
				.tag_type(TaggerTagDTO.Tag_type.ORACLE)
				.description(tag.description())
				.parent_ids(tag.parentIds().stream().map(UUID::toString).toList())
				.child_ids(tag.childIds().stream().map(UUID::toString).toList())
				.aliases(tag.aliases())
				.build();
	}

	private static TaggerEvidenceDTO toDto(TaggerEvidence evidence) {
		return TaggerEvidenceDTO.builder().oracle_id(evidence.oracleId().toString())
				.weight(TaggerEvidenceDTO.Weight.valueOf(evidence.weight().toUpperCase(java.util.Locale.ROOT)))
				.annotation(evidence.annotation()).build();
	}

	private static TaggerMappingDTO toDto(TaggerMapping mapping) {
		return TaggerMappingDTO.builder()
				.mapping_id(mapping.mappingId().toString())
				.tagger_tag_id(mapping.taggerTagId().toString())
				.canonical_tag_id(mapping.canonicalTagId().toString())
				.canonical_tag_key(mapping.canonicalTagKey())
				.canonical_label(mapping.canonicalLabel())
				.created_by(mapping.createdBy())
				.created_at(mapping.createdAt().toLocalDateTime())
				.revoked_by(mapping.revokedBy())
				.revoked_at(mapping.revokedAt() == null ? null : mapping.revokedAt().toLocalDateTime())
				.build();
	}
}
