package com.deckbuilder.mtgdeckbuilder.infrastructure.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

@Entity
@Table(name = "tagger_import_evidence")
@Getter
@Setter
@NoArgsConstructor
public class TaggerImportEvidenceEntity {
	@Id
	private UUID id;

	@Column(name = "run_id", nullable = false)
	private UUID runId;

	@Column(name = "tagger_tag_id", nullable = false)
	private UUID taggerTagId;

	@Column(name = "oracle_id", nullable = false)
	private UUID oracleId;

	@Column(nullable = false, columnDefinition = "TEXT")
	private String weight;

	@Column(columnDefinition = "TEXT")
	private String annotation;
}
