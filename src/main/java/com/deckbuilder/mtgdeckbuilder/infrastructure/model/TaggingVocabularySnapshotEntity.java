package com.deckbuilder.mtgdeckbuilder.infrastructure.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import tools.jackson.databind.JsonNode;

import java.time.OffsetDateTime;

@Entity
@Table(name = "tagging_vocabulary_snapshots")
@Getter
@Setter
@NoArgsConstructor
public class TaggingVocabularySnapshotEntity {
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long version;

	@Column(nullable = false, unique = true, length = 64)
	private String fingerprint;

	@JdbcTypeCode(SqlTypes.JSON)
	@Column(nullable = false, columnDefinition = "jsonb")
	private JsonNode snapshot;

	@Column(name = "created_at", nullable = false)
	private OffsetDateTime createdAt;
}
