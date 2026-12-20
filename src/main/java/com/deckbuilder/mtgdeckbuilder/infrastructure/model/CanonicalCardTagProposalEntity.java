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
@Table(name = "canonical_card_tag_proposals")
@Getter
@Setter
@NoArgsConstructor
public class CanonicalCardTagProposalEntity {
	@Id
	private UUID id;

	@Column(name = "proposed_key", nullable = false, columnDefinition = "TEXT")
	private String proposedKey;

	@Column(name = "label_es", nullable = false, columnDefinition = "TEXT")
	private String labelEs;

	@Column(name = "label_en", nullable = false, columnDefinition = "TEXT")
	private String labelEn;

	@Column(nullable = false, columnDefinition = "TEXT")
	private String definition;

	@Column(nullable = false, columnDefinition = "TEXT")
	private String family;

	@Column(nullable = false, columnDefinition = "TEXT")
	private String visibility;

	@Column(nullable = false, columnDefinition = "TEXT")
	private String status;

	@Column(name = "created_by", nullable = false, columnDefinition = "TEXT")
	private String createdBy;

	@Column(name = "reviewed_by", columnDefinition = "TEXT")
	private String reviewedBy;

	@Column(name = "merged_into_tag_id")
	private UUID mergedIntoTagId;

	@Column(name = "review_note", columnDefinition = "TEXT")
	private String reviewNote;

	@Column(name = "created_at", nullable = false)
	private OffsetDateTime createdAt;

	@Column(name = "reviewed_at")
	private OffsetDateTime reviewedAt;
}
