package com.deckbuilder.mtgdeckbuilder.model;

import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
public class CardPrintingsResult {
	private List<CardPrinting> items;
	private int totalCount;

	public static CardPrintingsResult of(List<CardPrinting> items, int totalCount) {
		return CardPrintingsResult.builder().items(items).totalCount(totalCount).build();
	}
}
