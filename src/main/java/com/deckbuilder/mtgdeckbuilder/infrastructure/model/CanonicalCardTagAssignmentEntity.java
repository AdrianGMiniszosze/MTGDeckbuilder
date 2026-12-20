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
@Table(name = "canonical_card_tag_assignments")
@Getter
@Setter
@NoArgsConstructor
public class CanonicalCardTagAssignmentEntity {
	@Id
	private UUID id;

	@Column(name = "tag_id", nullable = false)
	private UUID tagId;

	@Column(name = "oracle_id")
	private UUID oracleId;

	@Column(name = "fallback_card_id")
	private Long fallbackCardId;

	@Column(nullable = false, columnDefinition = "TEXT")
	private String intensity;

	@Column(nullable = false, columnDefinition = "TEXT")
	private String confidence;

	@Column(nullable = false, columnDefinition = "TEXT")
	private String source;

	@Column(columnDefinition = "TEXT")
	private String evidence;

	@Column(name = "vocabulary_version", nullable = false)
	private Long vocabularyVersion;

	@Column(name = "model_version", columnDefinition = "TEXT")
	private String modelVersion;

	@Column(name = "playbook_version", columnDefinition = "TEXT")
	private String playbookVersion;

	@Column(name = "is_locked", nullable = false)
	private boolean locked;

	@Column(name = "created_by", nullable = false, columnDefinition = "TEXT")
	private String createdBy;

	@Column(name = "updated_by", nullable = false, columnDefinition = "TEXT")
	private String updatedBy;

	@Column(name = "created_at", nullable = false)
	private OffsetDateTime createdAt;

	@Column(name = "updated_at", nullable = false)
	private OffsetDateTime updatedAt;
}
