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
@Table(name = "canonical_card_tag_keys")
@Getter
@Setter
@NoArgsConstructor
public class CanonicalCardTagKeyEntity {
	@Id
	@Column(name = "alias_key", columnDefinition = "TEXT")
	private String aliasKey;

	@Column(name = "tag_id", nullable = false)
	private UUID tagId;

	@Column(name = "key_type", nullable = false, columnDefinition = "TEXT")
	private String keyType;

	@Column(name = "created_by", nullable = false, columnDefinition = "TEXT")
	private String createdBy;

	@Column(name = "created_at", nullable = false)
	private OffsetDateTime createdAt;
}
