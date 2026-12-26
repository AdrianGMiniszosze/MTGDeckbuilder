package com.deckbuilder.mtgdeckbuilder.application;

import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckEntity;
import com.deckbuilder.mtgdeckbuilder.model.Actor;
import com.deckbuilder.mtgdeckbuilder.model.Deck;
import com.deckbuilder.mtgdeckbuilder.model.DeckListResult;
import com.deckbuilder.mtgdeckbuilder.model.DeckReviewDecision;
import com.deckbuilder.mtgdeckbuilder.model.DeckStatus;
import com.deckbuilder.mtgdeckbuilder.model.DeckSummaryListResult;
import com.deckbuilder.mtgdeckbuilder.model.DeckValidationResult;
import com.deckbuilder.mtgdeckbuilder.model.ValidationStatus;

import java.util.List;
import java.util.Optional;

public interface DeckService {
	List<Deck> getAll(int pageSize, int pageNumber, Long userId, Long formatId, DeckStatus status, Actor viewer);
	DeckListResult getAllPage(int pageSize, int pageNumber, Long userId, Long formatId, DeckStatus status, Actor viewer);
	DeckListResult getAllPage(int pageSize, int pageNumber, Long userId, Long formatId, DeckStatus status,
			String name, Boolean hasIssues, ValidationStatus validationStatus, Actor viewer);
	DeckSummaryListResult getSummaryPage(int pageSize, int pageNumber, Long userId, Long formatId,
			DeckStatus status, Actor viewer);
	DeckSummaryListResult getSummaryPage(int pageSize, int pageNumber, Long userId, Long formatId,
			DeckStatus status, String name, Boolean hasIssues, ValidationStatus validationStatus,
			boolean includeValidation, Actor viewer);
	Optional<Deck> findById(Long id);
	/**
	 * Lightweight header read for authorization checks: no card rows, cards,
	 * sets or commanders are loaded.
	 */
	Optional<Deck> findHeader(Long id);
	/**
	 * Deck and diagnosis built from one set of row/card reads. Read endpoints use
	 * it so the validation does not reload the deck it just mapped.
	 */
	Optional<DeckWithValidation> findWithValidation(Long id);

	/** Use only after validating a private share-link capability. */
	Optional<DeckWithValidation> findSharedWithValidation(Long id);
	/**
	 * Deck and diagnosis for a freshly mutated managed entity, built from one
	 * set of row/card reads. Used by write services that already hold the entity.
	 */
	DeckWithValidation buildWithValidation(DeckEntity deck);
	List<Deck> findByUserId(Long userId, int pageSize, int pageNumber);
	DeckListResult findByUserIdPage(Long userId, int pageSize, int pageNumber);
	List<Deck> findByFormat(Long formatId);
	Deck create(Deck deck);
	DeckWithValidation createWithValidation(Deck deck);
	Deck duplicate(Long sourceDeckId, String deckName, Long ownerUserId);
	DeckWithValidation duplicateWithValidation(Long sourceDeckId, String deckName, Long ownerUserId);
	DeckWithValidation copySharedWithValidation(Long sourceDeckId, String deckName, Long ownerUserId);
	Deck update(Long id, Deck deck);
	DeckWithValidation updateWithValidation(Long id, Deck deck);
	DeckWithValidation updateWithValidation(Long id, Deck deck, Long expectedVersion);
	boolean deleteById(Long id);
	boolean deleteById(Long id, Long expectedVersion);

	// Lifecycle: draft -> pending_review -> published, with rejection back to draft
	DeckValidationResult validate(Long deckId);
	Deck submitForReview(Long deckId);
	DeckWithValidation submitForReviewWithValidation(Long deckId);
	DeckWithValidation submitForReviewWithValidation(Long deckId, Long expectedVersion);
	Deck review(Long deckId, DeckReviewDecision decision, String note, Long reviewerId);
	DeckWithValidation reviewWithValidation(Long deckId, DeckReviewDecision decision, String note, Long reviewerId);
	DeckWithValidation reviewWithValidation(Long deckId, DeckReviewDecision decision, String note, Long reviewerId,
			Long expectedVersion);
	Deck unpublish(Long deckId);
	DeckWithValidation unpublishWithValidation(Long deckId);
	DeckWithValidation unpublishWithValidation(Long deckId, Long expectedVersion);

	// Card management
	Deck addCard(Long deckId, Long cardId, int quantity, String section, String finish);
	DeckWithValidation addCardWithValidation(Long deckId, Long cardId, int quantity, String section, String finish);
	DeckWithValidation addCardWithValidation(Long deckId, Long cardId, int quantity, String section, String finish,
			Long expectedVersion);
	Deck removeCard(Long deckId, Long cardId, int quantity, String section, String finish);
	DeckWithValidation removeCardWithValidation(Long deckId, Long cardId, int quantity, String section,
			String finish);
	DeckWithValidation removeCardWithValidation(Long deckId, Long cardId, int quantity, String section, String finish,
			Long expectedVersion);
	Deck moveCard(Long deckId, Long cardId, String fromSection, String fromFinish, String toSection, String toFinish,
			Integer quantity);
	DeckWithValidation moveCardWithValidation(Long deckId, Long cardId, String fromSection, String fromFinish,
			String toSection, String toFinish, Integer quantity, Long expectedVersion);
	Deck setCardQuantity(Long deckId, Long cardId, Integer quantity, String section, String finish);
	DeckWithValidation setCardQuantityWithValidation(Long deckId, Long cardId, Integer quantity, String section,
			String finish, Long expectedVersion);
	Deck moveToFolder(Long deckId, Long folderId);
	DeckWithValidation moveToFolderWithValidation(Long deckId, Long folderId);
	DeckWithValidation moveToFolderWithValidation(Long deckId, Long folderId, Long expectedVersion);

	Deck setCover(Long deckId, Long cardId);
	DeckWithValidation setCoverWithValidation(Long deckId, Long cardId);
	DeckWithValidation setCoverWithValidation(Long deckId, Long cardId, Long expectedVersion);
	Deck setCompanion(Long deckId, Long cardId);
	DeckWithValidation setCompanionWithValidation(Long deckId, Long cardId);
	DeckWithValidation setCompanionWithValidation(Long deckId, Long cardId, Long expectedVersion);

	record DeckWithValidation(Deck deck, DeckValidationResult validation) {
	}
}
