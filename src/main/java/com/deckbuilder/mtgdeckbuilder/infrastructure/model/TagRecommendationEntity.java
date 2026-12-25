package com.deckbuilder.mtgdeckbuilder.infrastructure.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "tag_recommendations")
@Getter
@Setter
@NoArgsConstructor
public class TagRecommendationEntity {
	@Id
	private UUID id;

	@Column(name = "run_id", nullable = false)
	private UUID runId;

	@Column(name = "oracle_id")
	private UUID oracleId;

	@Column(name = "fallback_card_id")
	private Long fallbackCardId;

	@Column(name = "tag_id", nullable = false)
	private UUID tagId;

	@Column(nullable = false, columnDefinition = "TEXT")
	private String intensity;

	@Column(nullable = false, columnDefinition = "TEXT")
	private String confidence;

	@Column(nullable = false, columnDefinition = "TEXT")
	private String evidence;

	@Column(nullable = false, columnDefinition = "TEXT")
	private String status;

	@Column(name = "created_at", nullable = false)
	private OffsetDateTime createdAt;

	@Column(name = "reviewed_by", columnDefinition = "TEXT")
	private String reviewedBy;

	@Column(name = "reviewed_at")
	private OffsetDateTime reviewedAt;

	@Column(name = "review_note", columnDefinition = "TEXT")
	private String reviewNote;
}
