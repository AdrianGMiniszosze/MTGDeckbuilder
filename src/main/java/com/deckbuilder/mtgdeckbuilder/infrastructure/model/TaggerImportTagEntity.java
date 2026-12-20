package com.deckbuilder.mtgdeckbuilder.infrastructure.model;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.UUID;

@Entity
@Table(name = "tagger_import_tags")
@Getter
@Setter
@NoArgsConstructor
public class TaggerImportTagEntity {
	@Id
	private UUID id;

	@Column(name = "run_id", nullable = false)
	private UUID runId;

	@Column(name = "tagger_tag_id", nullable = false)
	private UUID taggerTagId;

	@Column(nullable = false, columnDefinition = "TEXT")
	private String slug;

	@Column(nullable = false, columnDefinition = "TEXT")
	private String label;

	@Column(nullable = false, columnDefinition = "TEXT")
	private String uri;

	@Column(name = "tag_type", nullable = false, columnDefinition = "TEXT")
	private String tagType;

	@Column(columnDefinition = "TEXT")
	private String description;

	@JdbcTypeCode(SqlTypes.JSON)
	@Column(name = "parent_ids", nullable = false, columnDefinition = "jsonb")
	private JsonNode parentIds;

	@JdbcTypeCode(SqlTypes.JSON)
	@Column(name = "child_ids", nullable = false, columnDefinition = "jsonb")
	private JsonNode childIds;

	@JdbcTypeCode(SqlTypes.JSON)
	@Column(nullable = false, columnDefinition = "jsonb")
	private JsonNode aliases;
}
