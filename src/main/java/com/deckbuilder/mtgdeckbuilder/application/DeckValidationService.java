package com.deckbuilder.mtgdeckbuilder.application;

import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardInDeckEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckEntity;
import com.deckbuilder.mtgdeckbuilder.model.DeckValidationResult;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Evaluates deck composition against the rules of its format.
 *
 * <p>
 * General format and completeness issues remain diagnostic for drafts.
 * Content writes separately enforce the copy limit for counted sections (ADR-008).
 * Publishing turns the remaining {@code errors} into a rejection (ADR-007).
 * Format policy lives only in Java; the database enforces data shape.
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
	 * proposed set of rows. The affected section controls whether the write is
	 * counted; maybeboard edits always return empty.
	 */
	Optional<CopyLimitViolation> checkCopyLimit(DeckEntity deck, List<CardInDeckEntity> entries, Long cardId,
			String section);

	/**
	 * Checks only identities named by {@code affectedCardIds}; used by full
	 * content replacements and imports to avoid rejecting unrelated legacy rows.
	 */
	Optional<CopyLimitViolation> checkCopyLimits(DeckEntity deck, List<CardInDeckEntity> entries,
			Set<Long> affectedCardIds);

	record CopyLimitViolation(String cardName, int currentQuantity, int maxAllowed, Long cardId) {
		public CopyLimitViolation(String cardName, int currentQuantity, int maxAllowed) {
			this(cardName, currentQuantity, maxAllowed, null);
		}
	}
}
