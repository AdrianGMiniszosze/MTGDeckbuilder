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
@Table(name = "tagging_vocabulary_gaps")
@Getter
@Setter
@NoArgsConstructor
public class TaggingVocabularyGapEntity {
	@Id
	private UUID id;

	@Column(name = "run_id", nullable = false)
	private UUID runId;

	@Column(name = "oracle_id")
	private UUID oracleId;

	@Column(name = "fallback_card_id")
	private Long fallbackCardId;

	@Column(name = "suggested_key", columnDefinition = "TEXT")
	private String suggestedKey;

	@Column(nullable = false, columnDefinition = "TEXT")
	private String explanation;

	@Column(name = "created_at", nullable = false)
	private OffsetDateTime createdAt;
}
