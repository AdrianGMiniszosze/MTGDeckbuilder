package com.deckbuilder.mtgdeckbuilder.infrastructure.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "tagging_runs")
@Getter
@Setter
@NoArgsConstructor
public class TaggingRunEntity {
	@Id
	private UUID id;

	@Column(nullable = false, columnDefinition = "TEXT")
	private String mode;

	@Column(nullable = false, columnDefinition = "TEXT")
	private String status;

	@Column(name = "error_code", columnDefinition = "TEXT")
	private String errorCode;

	@Column(name = "checkpoint_oracle_id")
	private UUID checkpointOracleId;

	@Column(name = "checkpoint_card_id")
	private Long checkpointCardId;

	@Column(columnDefinition = "TEXT")
	private String provider;

	@Column(columnDefinition = "TEXT")
	private String model;

	@Column(name = "playbook_version", nullable = false, columnDefinition = "TEXT")
	private String playbookVersion;

	@Column(name = "vocabulary_version", nullable = false)
	private Long vocabularyVersion;

	@Column(name = "vocabulary_fingerprint", nullable = false, length = 64)
	private String vocabularyFingerprint;

	@Column(name = "processed_count", nullable = false)
	private int processedCount;

	@Column(name = "skipped_count", nullable = false)
	private int skippedCount;

	@Column(name = "proposed_count", nullable = false)
	private int proposedCount;

	@Column(name = "abstained_count", nullable = false)
	private int abstainedCount;

	@Column(name = "failed_count", nullable = false)
	private int failedCount;

	@Column(name = "input_tokens")
	private Long inputTokens;

	@Column(name = "output_tokens")
	private Long outputTokens;

	@Column(name = "estimated_cost", precision = 18, scale = 8)
	private BigDecimal estimatedCost;

	@Column(name = "duration_millis")
	private Long durationMillis;

	@Column(name = "started_at", nullable = false)
	private OffsetDateTime startedAt;

	@Column(name = "completed_at")
	private OffsetDateTime completedAt;
}
