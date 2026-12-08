package com.deckbuilder.mtgdeckbuilder.infrastructure;

import java.util.Locale;

/**
 * Builds the case-insensitive "contains" pattern used by the LIKE filters,
 * escaping {@code %}, {@code _} and the escape character so they match
 * literally.
 */
public final class SqlLikePattern {

	private SqlLikePattern() {
	}

	/** Returns null when there is nothing to search for. */
	public static String contains(String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		final String escaped = value.trim()
			.replace("\\", "\\\\")
			.replace("%", "\\%")
			.replace("_", "\\_");
		return "%" + escaped.toLowerCase(Locale.ROOT) + "%";
	}
}
