package com.deckbuilder.mtgdeckbuilder.contract.mapper;

import com.deckbuilder.apigenerator.openapi.api.model.TaggingRecommendationDTO;
import com.deckbuilder.apigenerator.openapi.api.model.TaggingRecommendationListResponseDTO;
import com.deckbuilder.apigenerator.openapi.api.model.TaggingRunDTO;
import com.deckbuilder.apigenerator.openapi.api.model.TaggingRunItemDTO;
import com.deckbuilder.apigenerator.openapi.api.model.TaggingRunItemListResponseDTO;
import com.deckbuilder.apigenerator.openapi.api.model.TaggingRunListResponseDTO;
import com.deckbuilder.apigenerator.openapi.api.model.TaggingVocabularyGapDTO;
import com.deckbuilder.apigenerator.openapi.api.model.TaggingVocabularyGapListResponseDTO;
import com.deckbuilder.mtgdeckbuilder.infrastructure.config.PaginationConfig;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TagRecommendationView;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingRunItemView;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingRunView;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingVocabularyGapView;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Component;

import java.util.Locale;

@Component
public class TaggingReviewMapper {
	public TaggingRecommendationDTO toDto(TagRecommendationView recommendation) {
		return TaggingRecommendationDTO.builder()
				.id(recommendation.id().toString())
				.run_id(recommendation.runId().toString())
				.oracle_id(string(recommendation.oracleId()))
				.fallback_card_id(recommendation.fallbackCardId())
				.tag_id(recommendation.tagId().toString())
				.intensity(TaggingRecommendationDTO.Intensity.valueOf(
						recommendation.intensity().toUpperCase(Locale.ROOT)))
				.confidence(TaggingRecommendationDTO.Confidence.valueOf(
						recommendation.confidence().toUpperCase(Locale.ROOT)))
				.evidence(recommendation.evidence())
				.status(TaggingRecommendationDTO.Status.valueOf(recommendation.status().toUpperCase(Locale.ROOT)))
				.created_at(recommendation.createdAt().toLocalDateTime())
				.reviewed_by(recommendation.reviewedBy())
				.reviewed_at(recommendation.reviewedAt() == null ? null : recommendation.reviewedAt().toLocalDateTime())
				.review_note(recommendation.reviewNote())
				.assignment_conflict(recommendation.assignmentConflict())
				.build();
	}

	public TaggingRecommendationListResponseDTO toRecommendationList(Page<TagRecommendationView> page) {
		return TaggingRecommendationListResponseDTO.builder()
				.items(page.getContent().stream().map(this::toDto).toList())
				.total_count(Math.toIntExact(page.getTotalElements()))
				.page_info(PaginationConfig.pageInfo(page.getNumber(), page.getSize(),
						Math.toIntExact(page.getTotalElements())))
				.build();
	}

	public TaggingRunDTO toDto(TaggingRunView run) {
		return TaggingRunDTO.builder()
				.id(run.id().toString())
				.mode(TaggingRunDTO.Mode.valueOf(run.mode().toUpperCase(Locale.ROOT)))
				.status(TaggingRunDTO.Status.valueOf(run.status().toUpperCase(Locale.ROOT)))
				.provider(run.provider())
				.model(run.model())
				.playbook_version(run.playbookVersion())
				.vocabulary_version(run.vocabularyVersion())
				.vocabulary_fingerprint(run.vocabularyFingerprint())
				.processed(run.processed())
				.skipped(run.skipped())
				.proposed(run.proposed())
				.abstained(run.abstained())
				.failed(run.failed())
				.input_tokens(run.inputTokens())
				.output_tokens(run.outputTokens())
				.estimated_cost(run.estimatedCost() == null ? null : run.estimatedCost().doubleValue())
				.duration_millis(run.durationMillis())
				.started_at(run.startedAt().toLocalDateTime())
				.completed_at(run.completedAt() == null ? null : run.completedAt().toLocalDateTime())
				.build();
	}

	public TaggingRunListResponseDTO toRunList(Page<TaggingRunView> page) {
		return TaggingRunListResponseDTO.builder()
				.items(page.getContent().stream().map(this::toDto).toList())
				.total_count(Math.toIntExact(page.getTotalElements()))
				.page_info(PaginationConfig.pageInfo(page.getNumber(), page.getSize(),
						Math.toIntExact(page.getTotalElements())))
				.build();
	}

	public TaggingRunItemDTO toDto(TaggingRunItemView item) {
		return TaggingRunItemDTO.builder()
				.id(item.id().toString())
				.oracle_id(string(item.oracleId()))
				.fallback_card_id(item.fallbackCardId())
				.content_fingerprint(item.contentFingerprint())
				.outcome(TaggingRunItemDTO.Outcome.valueOf(item.outcome().toUpperCase(Locale.ROOT)))
				.error_code(item.errorCode() == null ? null
						: TaggingRunItemDTO.Error_code.valueOf(item.errorCode()))
				.created_at(item.createdAt().toLocalDateTime())
				.build();
	}

	public TaggingRunItemListResponseDTO toRunItemList(Page<TaggingRunItemView> page) {
		return TaggingRunItemListResponseDTO.builder()
				.items(page.getContent().stream().map(this::toDto).toList())
				.total_count(Math.toIntExact(page.getTotalElements()))
				.page_info(PaginationConfig.pageInfo(page.getNumber(), page.getSize(),
						Math.toIntExact(page.getTotalElements())))
				.build();
	}

	public TaggingVocabularyGapDTO toDto(TaggingVocabularyGapView gap) {
		return TaggingVocabularyGapDTO.builder()
				.id(gap.id().toString())
				.run_id(gap.runId().toString())
				.oracle_id(string(gap.oracleId()))
				.fallback_card_id(gap.fallbackCardId())
				.suggested_key(gap.suggestedKey())
				.explanation(gap.explanation())
				.created_at(gap.createdAt().toLocalDateTime())
				.build();
	}

	public TaggingVocabularyGapListResponseDTO toGapList(Page<TaggingVocabularyGapView> page) {
		return TaggingVocabularyGapListResponseDTO.builder()
				.items(page.getContent().stream().map(this::toDto).toList())
				.total_count(Math.toIntExact(page.getTotalElements()))
				.page_info(PaginationConfig.pageInfo(page.getNumber(), page.getSize(),
						Math.toIntExact(page.getTotalElements())))
				.build();
	}

	private static String string(java.util.UUID id) {
		return id == null ? null : id.toString();
	}
}
