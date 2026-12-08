package com.deckbuilder.mtgdeckbuilder.model;

import lombok.Builder;
import lombok.Data;

import java.util.List;

/**
 * One page of sets plus the total number of sets matching the query.
 */
@Data
@Builder
public class SetListResult {
	private List<Set> sets;
	private int totalCount;

	public static SetListResult of(List<Set> sets, int totalCount) {
		return SetListResult.builder().sets(sets).totalCount(totalCount).build();
	}
}
