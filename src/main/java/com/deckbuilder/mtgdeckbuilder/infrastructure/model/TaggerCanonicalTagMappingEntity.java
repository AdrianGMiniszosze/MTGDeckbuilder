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
@Table(name = "tagger_canonical_tag_mappings")
@Getter
@Setter
@NoArgsConstructor
public class TaggerCanonicalTagMappingEntity {
	@Id
	private UUID id;

	@Column(name = "tagger_tag_id", nullable = false)
	private UUID taggerTagId;

	@Column(name = "canonical_tag_id", nullable = false)
	private UUID canonicalTagId;

	@Column(name = "created_by", nullable = false, columnDefinition = "TEXT")
	private String createdBy;

	@Column(name = "created_at", nullable = false)
	private OffsetDateTime createdAt;

	@Column(name = "revoked_by", columnDefinition = "TEXT")
	private String revokedBy;

	@Column(name = "revoked_at")
	private OffsetDateTime revokedAt;
}
