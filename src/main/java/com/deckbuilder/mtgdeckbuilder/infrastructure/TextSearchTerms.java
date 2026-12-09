package com.deckbuilder.mtgdeckbuilder.infrastructure;

import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidQueryParameterException;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Parses the comma-separated {@code text_contains} query into AND terms.
 * Spaces inside a term are kept as a phrase; empty terms are ignored and
 * repeated terms are deduplicated case-insensitively.
 */
public final class TextSearchTerms {

	public static final int MAX_TERMS = 10;

	private TextSearchTerms() {
	}

	public static List<String> parse(String raw) {
		if (raw == null || raw.isBlank()) {
			return List.of();
		}

		final Map<String, String> unique = new LinkedHashMap<>();
		for (final String part : raw.split(",", -1)) {
			final String term = part.trim();
			if (!term.isEmpty()) {
				unique.putIfAbsent(term.toLowerCase(Locale.ROOT), term);
			}
		}

		if (unique.size() > MAX_TERMS) {
			throw new InvalidQueryParameterException(
					"text_contains supports at most " + MAX_TERMS + " comma-separated terms");
		}
		return List.copyOf(unique.values());
	}
}
