package com.deckbuilder.mtgdeckbuilder.model;

import java.util.List;

public record CanonicalCardTagData(
		String tagKey,
		String label,
		String definition,
		String family,
		String visibility,
		List<String> aliases) {
}
