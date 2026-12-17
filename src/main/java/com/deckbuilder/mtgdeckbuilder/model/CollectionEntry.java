package com.deckbuilder.mtgdeckbuilder.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;

/**
 * One physical variant of a card in a user's private collection. The card and
 * set summary is denormalized here so list responses never trigger a query per
 * row; the service fills it from two batch lookups.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class CollectionEntry {
	private Long id;
	private Long userId;
	private Long cardId;
	private String cardName;
	/**
	 * The printing's set. Named cardSetId, not setId, because a Lombok builder
	 * method {@code setId(...)} would collide with the builder method for
	 * {@code id} and silently write the wrong field.
	 */
	private Long cardSetId;
	private String setName;
	private String setCode;
	private String collectorNumber;
	private String rarity;
	private String imageUrl;
	private String manaCost;
	private Integer cmc;
	private String typeLine;
	private String finish;
	private String condition;
	private String language;
	private Integer quantity;
	private LocalDateTime createdAt;
	private OffsetDateTime updatedAt;
}
