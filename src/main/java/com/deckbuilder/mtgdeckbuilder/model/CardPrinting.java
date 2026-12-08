package com.deckbuilder.mtgdeckbuilder.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CardPrinting {
	private Long id;
	private Long setId;
	private String setName;
	private String setCode;
	private String collectorNumber;
	private LocalDate releasedAt;
	private String rarity;
	private String imageUrl;
	private String layout;
	private boolean current;
}
