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
@Table(name = "tagger_import_runs")
@Getter
@Setter
@NoArgsConstructor
public class TaggerImportRunEntity {
	@Id
	private UUID id;

	@Column(nullable = false, unique = true)
	private Long version;

	@Column(name = "sha256", nullable = false, length = 64)
	private String sha256;

	@Column(name = "source_name", nullable = false, columnDefinition = "TEXT")
	private String sourceName;

	@Column(nullable = false)
	private String status;

	@Column(name = "tags_count", nullable = false)
	private int tagsCount;

	@Column(name = "evidence_count", nullable = false)
	private int evidenceCount;

	@Column(name = "unknown_oracle_count", nullable = false)
	private int unknownOracleCount;

	@Column(name = "error_count", nullable = false)
	private int errorCount;

	@Column(name = "started_at", nullable = false)
	private OffsetDateTime startedAt;

	@Column(name = "completed_at")
	private OffsetDateTime completedAt;
}
