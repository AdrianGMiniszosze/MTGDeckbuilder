package com.deckbuilder.mtgdeckbuilder.infrastructure.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "canonical_card_tag_audit")
@Getter
@Setter
@NoArgsConstructor
public class CanonicalCardTagAuditEntity {
	@Id
	private UUID id;

	@Column(nullable = false, columnDefinition = "TEXT")
	private String actor;

	@Column(nullable = false, columnDefinition = "TEXT")
	private String action;

	@Column(name = "target_type", nullable = false, columnDefinition = "TEXT")
	private String targetType;

	@Column(name = "target_id", nullable = false)
	private UUID targetId;

	@JdbcTypeCode(SqlTypes.JSON)
	@Column(nullable = false, columnDefinition = "jsonb")
	private Map<String, Object> details;

	@Column(name = "created_at", nullable = false)
	private OffsetDateTime createdAt;
}
