package com.deckbuilder.mtgdeckbuilder.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class Deck {
	private Long id;
	private String name;
	private String description;
	private LocalDateTime created;
	private LocalDateTime modified;
	private Boolean isPrivate;
	private String tournament;
	private String shareUrl;
	private Long parentDeckId;
	private Long folderId;
	private Long coverCardId;
	private String coverArtCropUrl;
	private Long formatId;
	private Long userId;
	private Long version;
	private Long companionCardId;
	private List<Long> commanderCardIds;
	private DeckStatus status;
	private LocalDateTime publishedAt;
	private LocalDateTime submittedAt;
	private LocalDateTime reviewedAt;
	private Long reviewedBy;
	private String reviewNote;
	private List<CardInDeck> cards;

	@Data
	@NoArgsConstructor
	@AllArgsConstructor
	@Builder
	public static class CardInDeck {
		private Long id;
		private Long cardId;
		private Long deckId;
		private int quantity;
		private String section;
		private String finish;
		private String cardName;
		private String manaCost;
		private Integer cmc;
		private String typeLine;
		private String cardType;
		private String rarity;
		private String power;
		private String toughness;
		private String imageUrl;
		private String artCropUrl;
		private String layout;
		private String cardSetCode;
		private String collectorNumber;
		private Integer copiesLimit;
		private UUID oracleId;

		public CardInDeck(Long id, Long cardId, Long deckId, int quantity, String section) {
			this.id = id;
			this.cardId = cardId;
			this.deckId = deckId;
			this.quantity = quantity;
			this.section = section;
			this.finish = "nonfoil";
		}

		public CardInDeck(Long id, Long cardId, Long deckId, int quantity, String section, String finish) {
			this(id, cardId, deckId, quantity, section);
			this.finish = finish;
		}
	}
}