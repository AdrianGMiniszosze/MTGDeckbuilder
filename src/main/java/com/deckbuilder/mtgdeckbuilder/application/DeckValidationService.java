package com.deckbuilder.mtgdeckbuilder.application;

import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardInDeckEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckEntity;
import com.deckbuilder.mtgdeckbuilder.model.DeckValidationResult;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Evaluates deck composition against the rules of its format.
 *
 * <p>
 * Nothing here rejects a save: saving is always allowed and the result is a
 * diagnosis. Publishing is what turns {@code errors} into a rejection
 * (ADR-007). Format policy lives only in Java; the database enforces data shape.
 */
public interface DeckValidationService {

	/**
	 * Evaluates the current contents of a deck.
	 *
	 * @param deckId the deck to evaluate
	 * @return the diagnosis; never throws for rule violations
	 * @throws com.deckbuilder.mtgdeckbuilder.infrastructure.exception.DeckNotFoundException
	 *             if the deck does not exist
	 * @throws com.deckbuilder.mtgdeckbuilder.infrastructure.exception.FormatNotFoundException
	 *             if the deck's format does not exist
	 */
	DeckValidationResult evaluate(Long deckId);

	/**
	 * Evaluates an already-loaded deck. Callers that just read the deck rows can
	 * reuse them instead of issuing the same queries twice.
	 *
	 * @param commanderCardIds loaded commanders, or null to load them only when
	 *            the format requires a commander
	 */
	DeckValidationResult evaluate(DeckEntity deck, List<CardInDeckEntity> entries,
			Map<Long, CardEntity> cardsById, List<Long> commanderCardIds);

	/**
	 * Evaluates several already-loaded decks while batching rows, cards, formats,
	 * commanders and legality reads. Used by summary pages so validation does not
	 * grow one query set per deck.
	 */
	Map<Long, DeckValidationResult> evaluateAll(List<DeckEntity> decks);

	/**
	 * Checks the copy limit for the oracle identity of one card against a
	 * proposed set of rows, reusing the same rules as the deck diagnosis. Used
	 * by atomic editor operations before writing. Returns empty when the card is
	 * unlimited or the identity stays within its limit.
	 */
	Optional<CopyLimitViolation> checkCopyLimit(DeckEntity deck, List<CardInDeckEntity> entries, Long cardId);

	record CopyLimitViolation(String cardName, int currentQuantity, int maxAllowed) {
	}
}
