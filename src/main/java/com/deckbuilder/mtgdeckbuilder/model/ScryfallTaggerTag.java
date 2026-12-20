package com.deckbuilder.mtgdeckbuilder.model;

import java.util.List;
import java.util.UUID;

public record ScryfallTaggerTag(
		UUID id,
		String slug,
		String label,
		String uri,
		String type,
		String description,
		List<UUID> parentIds,
		List<UUID> childIds,
		List<String> aliases,
		List<ScryfallTaggerEvidence> taggings) {
}
