package com.deckbuilder.mtgdeckbuilder.model;

import java.util.UUID;

public record PublicCanonicalCardTag(UUID tagId, String key, String labelEs, String labelEn, String intensity) {
}
