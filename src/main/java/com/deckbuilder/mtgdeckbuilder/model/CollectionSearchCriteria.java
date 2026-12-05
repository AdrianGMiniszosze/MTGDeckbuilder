package com.deckbuilder.mtgdeckbuilder.model;

import lombok.Builder;
import lombok.Data;

/**
 * Filters for the authenticated user's collection. {@code userId} is always
 * supplied by the service from the access token, never by the request.
 */
@Data
@Builder
public class CollectionSearchCriteria {
	private Long userId;
	private String search;
	private String set;
	private String rarity;
	private String finish;
	private String condition;
	private String language;
	private String sort;
	private String direction;
}
