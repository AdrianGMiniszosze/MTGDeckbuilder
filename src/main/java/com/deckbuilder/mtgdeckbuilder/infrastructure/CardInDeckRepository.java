package com.deckbuilder.mtgdeckbuilder.infrastructure;

import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardInDeckEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface CardInDeckRepository extends JpaRepository<CardInDeckEntity, Long> {
	List<CardInDeckEntity> findByDeckId(Long deckId);

	/**
	 * Loads the rows of several decks in one query, so list endpoints do not
	 * issue one query per deck.
	 */
	List<CardInDeckEntity> findByDeckIdIn(Collection<Long> deckIds);

	Optional<CardInDeckEntity> findByDeckIdAndCardIdAndSection(Long deckId, Long cardId, String section);

	void deleteByDeckIdAndCardIdAndSection(Long deckId, Long cardId, String section);

	/**
	 * Bulk delete. A JPQL statement is used instead of a derived delete because
	 * the derived variant loads every row and relies on the persistence context
	 * flush, which is fragile inside a larger update.
	 */
	@Modifying
	@Query("DELETE FROM CardInDeckEntity c WHERE c.deckId = :deckId")
	void deleteByDeckId(@Param("deckId") Long deckId);

	boolean existsByDeckIdAndCardIdAndSection(Long deckId, Long cardId, String section);

	/**
	 * Calculate total cards in a deck section, excluding a specific card
	 */
	@Query("SELECT COALESCE(SUM(cid.quantity), 0) " + "FROM CardInDeckEntity cid "
			+ "WHERE cid.deckId = :deckId AND cid.section = :section AND cid.cardId != :excludeCardId")
	Integer sumQuantityByDeckIdAndSectionExcludingCard(@Param("deckId") Long deckId, @Param("section") String section,
			@Param("excludeCardId") Long excludeCardId);

	/**
	 * Calculate total cards in a deck section
	 */
	@Query("SELECT COALESCE(SUM(cid.quantity), 0) " + "FROM CardInDeckEntity cid "
			+ "WHERE cid.deckId = :deckId AND cid.section = :section")
	Integer sumQuantityByDeckIdAndSection(@Param("deckId") Long deckId, @Param("section") String section);

	/**
	 * Section totals for several decks in one query. Used by the lightweight
	 * deck list; it returns projections instead of hydrating deck rows.
	 */
	@Query("""
			SELECT cid.deckId AS deckId, cid.section AS section, SUM(cid.quantity) AS quantity
			FROM CardInDeckEntity cid
			WHERE cid.deckId IN :deckIds
			GROUP BY cid.deckId, cid.section
			""")
	List<SectionCount> sumQuantitiesByDeckIds(@Param("deckIds") Collection<Long> deckIds);

	interface SectionCount {
		Long getDeckId();

		String getSection();

		Long getQuantity();
	}
}
