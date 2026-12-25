package com.deckbuilder.mtgdeckbuilder.model;

import java.util.UUID;

public record PublicCanonicalCardTag(UUID tagId, String key, String label, String intensity) {
}
