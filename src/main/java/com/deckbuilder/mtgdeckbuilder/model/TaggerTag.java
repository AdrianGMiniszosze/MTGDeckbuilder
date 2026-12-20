package com.deckbuilder.mtgdeckbuilder.model;

import java.util.List;
import java.util.UUID;

public record TaggerTag(
		UUID taggerTagId,
		long version,
		String slug,
		String label,
		String uri,
		String tagType,
		String description,
		List<UUID> parentIds,
		List<UUID> childIds,
		List<String> aliases) {
}
