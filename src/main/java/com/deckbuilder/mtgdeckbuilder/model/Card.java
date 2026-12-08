package com.deckbuilder.mtgdeckbuilder.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class Card {
	private Long id;
	private String name;
	private String manaCost;
	private Integer cmc;
	private String colorIdentity;
	private String typeLine;
	private String cardType;
	private String cardSupertype;
	private String rarity;
	private String cardText;
	private String flavorText;
	private String power;
	private String toughness;
	private String loyalty;
	private Integer copiesLimit;
	private Boolean isBasicLand;
	private String imageUrl;
	private String artCropUrl;
	private String layout;
	private Boolean foil;
	private Boolean gameChanger;
	private Long relatedCardId;
	private Long parentCardId;
	private String language;
	private String archetype;
	private Long cardSetId;
	private String cardSetName;
	private String cardSetCode;
	private LocalDate releasedAt;
	private String collectorNumber;
		private UUID scryfallId;
		private UUID oracleId;
		private OffsetDateTime importedAt;
		private OffsetDateTime updatedAt;
	private BigDecimal usd;
	private BigDecimal usdFoil;
	private BigDecimal usdEtched;
	private BigDecimal eur;
	private BigDecimal eurFoil;
	private BigDecimal eurEtched;
	private BigDecimal tix;
	private OffsetDateTime priceObservedAt;
	private List<CardFace> faces;
	private Boolean promo;
	private Boolean variation;
	private List<String> colors;
	private List<String> colorIdentityColors;
	private List<String> types;           // NEW: Separated card types (Creature, Instant, etc.)
	private List<String> supertypes;      // NEW: Separated supertypes (Legendary, Basic, etc.)
	private List<String> keywords;
	private List<String> subtypes;
}
