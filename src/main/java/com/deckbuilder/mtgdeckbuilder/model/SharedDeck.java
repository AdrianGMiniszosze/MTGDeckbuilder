package com.deckbuilder.mtgdeckbuilder.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Sanitized read-only view of a deck reached through a private share token.
 * Private library metadata (owner id, folder, share_url, version, review
 * fields, internal row ids) is intentionally absent.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SharedDeck {
	private String deckName;
	private String description;
	private String tournament;
	private Long formatId;
	private String formatName;
	private String ownerUsername;
	private Long coverCardId;
	private String coverArtCropUrl;
	private List<Long> commanderCardIds;
	private Long companionCardId;
	private List<Deck.CardInDeck> cards;
	private DeckValidationResult validation;
}
