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
@Table(name = "tagging_run_items")
@Getter
@Setter
@NoArgsConstructor
public class TaggingRunItemEntity {
	@Id
	private UUID id;

	@Column(name = "run_id", nullable = false)
	private UUID runId;

	@Column(name = "oracle_id")
	private UUID oracleId;

	@Column(name = "fallback_card_id")
	private Long fallbackCardId;

	@Column(name = "content_fingerprint", nullable = false, length = 64)
	private String contentFingerprint;

	@Column(nullable = false, columnDefinition = "TEXT")
	private String outcome;

	@Column(name = "error_code", columnDefinition = "TEXT")
	private String errorCode;

	@Column(name = "created_at", nullable = false)
	private OffsetDateTime createdAt;
}
