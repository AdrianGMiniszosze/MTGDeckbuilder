package com.deckbuilder.mtgdeckbuilder.application;

import com.deckbuilder.mtgdeckbuilder.model.Actor;
import com.deckbuilder.mtgdeckbuilder.model.Deck;
import com.deckbuilder.mtgdeckbuilder.model.DeckListResult;
import com.deckbuilder.mtgdeckbuilder.model.DeckReviewDecision;
import com.deckbuilder.mtgdeckbuilder.model.DeckStatus;
import com.deckbuilder.mtgdeckbuilder.model.DeckSummaryListResult;
import com.deckbuilder.mtgdeckbuilder.model.DeckValidationResult;

import java.util.List;
import java.util.Optional;

public interface DeckService {
	List<Deck> getAll(int pageSize, int pageNumber, Long userId, Long formatId, DeckStatus status, Actor viewer);
	DeckListResult getAllPage(int pageSize, int pageNumber, Long userId, Long formatId, DeckStatus status, Actor viewer);
	DeckSummaryListResult getSummaryPage(int pageSize, int pageNumber, Long userId, Long formatId,
			DeckStatus status, Actor viewer);
	Optional<Deck> findById(Long id);
	/**
	 * Deck and diagnosis built from one set of row/card reads. Read endpoints use
	 * it so the validation does not reload the deck it just mapped.
	 */
	Optional<DeckWithValidation> findWithValidation(Long id);
	List<Deck> findByUserId(Long userId, int pageSize, int pageNumber);
	DeckListResult findByUserIdPage(Long userId, int pageSize, int pageNumber);
	List<Deck> findByFormat(Long formatId);
	Deck create(Deck deck);
	Deck duplicate(Long sourceDeckId, String deckName, Long ownerUserId);
	Deck update(Long id, Deck deck);
	boolean deleteById(Long id);

	// Lifecycle: draft -> pending_review -> published, with rejection back to draft
	DeckValidationResult validate(Long deckId);
	Deck submitForReview(Long deckId);
	Deck review(Long deckId, DeckReviewDecision decision, String note, Long reviewerId);
	Deck unpublish(Long deckId);

	// Card management
	Deck addCard(Long deckId, Long cardId, int quantity, String section, String finish);
	Deck removeCard(Long deckId, Long cardId, int quantity, String section, String finish);
	Deck moveToFolder(Long deckId, Long folderId);

	Deck setCover(Long deckId, Long cardId);

	record DeckWithValidation(Deck deck, DeckValidationResult validation) {
	}
}