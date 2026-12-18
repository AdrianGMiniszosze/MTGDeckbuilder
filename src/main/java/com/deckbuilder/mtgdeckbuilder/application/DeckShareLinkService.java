package com.deckbuilder.mtgdeckbuilder.application;

import com.deckbuilder.mtgdeckbuilder.model.Actor;
import com.deckbuilder.mtgdeckbuilder.model.CreatedShareLink;
import com.deckbuilder.mtgdeckbuilder.model.DeckShareLink;
import com.deckbuilder.mtgdeckbuilder.model.SharedDeck;

import java.util.List;

/**
 * Private read-only deck links. Share tokens are capabilities: only their
 * SHA-256 digest is persisted and the raw token is returned once at creation.
 */
public interface DeckShareLinkService {

	CreatedShareLink create(Long deckId, Integer expiresInDays, Actor actor);

	List<DeckShareLink> list(Long deckId);

	void revoke(Long deckId, Long linkId, Actor actor);

	SharedDeck readShared(String token);

	DeckService.DeckWithValidation copyShared(String token, String deckName, Long ownerUserId);
}
