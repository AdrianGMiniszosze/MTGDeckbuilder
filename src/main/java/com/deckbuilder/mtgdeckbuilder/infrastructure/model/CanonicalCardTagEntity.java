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
@Table(name = "canonical_card_tags")
@Getter
@Setter
@NoArgsConstructor
public class CanonicalCardTagEntity {
	@Id
	private UUID id;

	@Column(name = "tag_key", nullable = false, unique = true, columnDefinition = "TEXT")
	private String tagKey;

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

	@Column(name = "merged_into_id")
	private UUID mergedIntoId;

	@Column(nullable = false)
	private Long version;

	@Column(name = "created_by", nullable = false, columnDefinition = "TEXT")
	private String createdBy;

	@Column(name = "updated_by", nullable = false, columnDefinition = "TEXT")
	private String updatedBy;

	@Column(name = "created_at", nullable = false)
	private OffsetDateTime createdAt;

	@Column(name = "updated_at", nullable = false)
	private OffsetDateTime updatedAt;
}
