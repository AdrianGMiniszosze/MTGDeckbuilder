package com.deckbuilder.mtgdeckbuilder.infrastructure.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/**
 * Private inventory row. The card and set are not mapped as relations on
 * purpose: list queries load them in batches, and the relational shape stays
 * exactly what the Flyway migration declares.
 */
@Entity
@Table(name = "collection_entries",
		uniqueConstraints = @UniqueConstraint(name = "uq_collection_entry_identity",
				columnNames = { "user_id", "card_id", "finish", "condition", "language" }),
		indexes = { @Index(name = "idx_collection_entries_user", columnList = "user_id"),
				@Index(name = "idx_collection_entries_user_updated", columnList = "user_id, updated_at") })
@Data
@NoArgsConstructor
public class CollectionEntryEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "user_id", nullable = false)
	private Long userId;

	@Column(name = "card_id", nullable = false)
	private Long cardId;

	@Column(nullable = false)
	private String finish;

	@Column(name = "condition", nullable = false)
	private String condition;

	@Column(nullable = false)
	private String language;

	@Column(nullable = false)
	private Integer quantity;

	@Column(name = "created_at", nullable = false)
	private LocalDateTime createdAt;

	@Generated(event = { EventType.INSERT, EventType.UPDATE })
	@Column(name = "updated_at", nullable = false, insertable = false, updatable = false)
	private OffsetDateTime updatedAt;

	@PrePersist
	protected void onCreate() {
		final LocalDateTime now = LocalDateTime.now();
		if (this.createdAt == null) {
			this.createdAt = now;
		}
		if (this.updatedAt == null) {
			this.updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
		}
	}

	@PreUpdate
	protected void onUpdate() {
		this.updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
	}
}
