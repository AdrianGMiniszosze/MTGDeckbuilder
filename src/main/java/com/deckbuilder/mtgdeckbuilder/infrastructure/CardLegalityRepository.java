package com.deckbuilder.mtgdeckbuilder.infrastructure;

import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardLegalityEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardLegalityId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface CardLegalityRepository extends JpaRepository<CardLegalityEntity, CardLegalityId> {

    /**
     * Legality rows of several cards in one format, for deck-wide evaluations.
     */
    List<CardLegalityEntity> findByFormatIdAndCardIdIn(Long formatId, Collection<Long> cardIds);

    /**
     * Every legality row of a card, joined with its format so the ficha can
     * order and render it without an N+1 lookup.
     */
    @Query("""
            SELECT cl FROM CardLegalityEntity cl
            JOIN FETCH cl.format f
            WHERE cl.cardId = :cardId
            ORDER BY f.name ASC, f.id ASC
            """)
    List<CardLegalityEntity> findAllByCardIdOrdered(@Param("cardId") Long cardId);

    /**
     * Check if a card is banned in a specific format
     */
    @Query("SELECT CASE WHEN COUNT(cl) > 0 THEN true ELSE false END " +
           "FROM CardLegalityEntity cl " +
           "WHERE cl.cardId = :cardId AND cl.formatId = :formatId AND cl.legalityStatus = 'banned'")
    boolean isCardBanned(@Param("cardId") Long cardId, @Param("formatId") Long formatId);
}
