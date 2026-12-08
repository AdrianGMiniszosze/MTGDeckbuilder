package com.deckbuilder.mtgdeckbuilder.infrastructure.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Private folder used to organise one user's decks. A folder may have at most
 * one parent level; that limit is enforced by the service, not the schema.
 */
@Entity
@Table(name = "deck_folders")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DeckFolderEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "user_id", nullable = false)
	private Long userId;

	@Column(name = "parent_id")
	private Long parentId;

	@Column(nullable = false, length = 100)
	private String name;

	@Column(name = "created_at", nullable = false)
	private LocalDateTime created;

	@Column(name = "updated_at", nullable = false)
	private LocalDateTime modified;

	@PrePersist
	protected void onCreate() {
		final LocalDateTime now = LocalDateTime.now();
		if (this.created == null) {
			this.created = now;
		}
		this.modified = now;
	}

	@PreUpdate
	protected void onUpdate() {
		this.modified = LocalDateTime.now();
	}
}
