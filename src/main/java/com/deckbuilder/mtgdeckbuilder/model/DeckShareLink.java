package com.deckbuilder.mtgdeckbuilder.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Metadata of a private read-only share link. The raw token is never part of
 * this model; only its creation response carries it once.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DeckShareLink {
	private Long id;
	private Long deckId;
	private LocalDateTime createdAt;
	private LocalDateTime expiresAt;
	private LocalDateTime revokedAt;
	private boolean active;
}
