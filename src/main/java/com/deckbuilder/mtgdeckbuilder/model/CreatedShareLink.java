package com.deckbuilder.mtgdeckbuilder.model;

/**
 * Result of creating a private share link. The token and URL are returned only
 * here; callers must never log or persist them in clear text.
 */
public record CreatedShareLink(DeckShareLink link, String token, String url) {
}
