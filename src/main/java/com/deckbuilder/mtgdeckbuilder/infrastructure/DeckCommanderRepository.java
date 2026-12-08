package com.deckbuilder.mtgdeckbuilder.infrastructure;

import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckCommanderEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckCommanderId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface DeckCommanderRepository extends JpaRepository<DeckCommanderEntity, DeckCommanderId> {

	List<DeckCommanderEntity> findByDeckId(Long deckId);

	/**
	 * Loads the commanders of several decks in one query, so list endpoints do
	 * not issue one query per deck.
	 */
	List<DeckCommanderEntity> findByDeckIdIn(Collection<Long> deckIds);

	void deleteByDeckId(Long deckId);

	/**
	 * Removes the commander role when the card no longer exists in the deck, so
	 * no {@code deck_commander} row points at an absent card.
	 */
	@Modifying
	@Query("DELETE FROM DeckCommanderEntity c WHERE c.deckId = :deckId AND c.cardId = :cardId")
	void deleteByDeckIdAndCardId(@Param("deckId") Long deckId, @Param("cardId") Long cardId);
}
