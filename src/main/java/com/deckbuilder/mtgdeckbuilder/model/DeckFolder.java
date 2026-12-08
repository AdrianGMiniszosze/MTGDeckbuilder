package com.deckbuilder.mtgdeckbuilder.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Private folder that organises one user's decks. It never affects deck
 * visibility or publication; it is library organisation only.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DeckFolder {
	private Long id;
	private Long userId;
	private Long parentId;
	private String name;
	private LocalDateTime created;
	private LocalDateTime modified;
}
