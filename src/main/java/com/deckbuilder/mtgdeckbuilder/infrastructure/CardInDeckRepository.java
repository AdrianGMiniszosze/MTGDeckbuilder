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

	Optional<CardInDeckEntity> findByDeckIdAndCardIdAndSectionAndFinish(Long deckId, Long cardId, String section,
			String finish);

	/**
	 * Newest non-land card in the main section, used for the derived cover.
	 */
	@Query(value = """
			SELECT cd.card_id
			FROM card_deck cd
			JOIN cards c ON c.id = cd.card_id
			WHERE cd.deck_id = :deckId
			  AND cd.section = 'main'
			  AND LOWER(c.type_line) NOT LIKE '%land%'
			ORDER BY cd.added_at DESC, cd.id DESC
			LIMIT 1
			""", nativeQuery = true)
	List<Long> findLatestNonLandMainCard(@Param("deckId") Long deckId);

	/**
	 * Oldest card in the main section, used when every card is a land.
	 */
	@Query(value = """
			SELECT cd.card_id
			FROM card_deck cd
			WHERE cd.deck_id = :deckId
			  AND cd.section = 'main'
			ORDER BY cd.added_at ASC, cd.id ASC
			LIMIT 1
			""", nativeQuery = true)
	List<Long> findFirstMainCard(@Param("deckId") Long deckId);

	boolean existsByDeckIdAndCardId(Long deckId, Long cardId);

	/**
	 * Bulk delete. A JPQL statement avoids loading the row and marking it as
	 * removed in the persistence context: merging the deck afterwards would
	 * cascade into a collection that still references the deleted instance
	 * and throw {@code ObjectDeletedException}.
	 */
	@Modifying
	@Query("DELETE FROM CardInDeckEntity c WHERE c.deckId = :deckId AND c.cardId = :cardId AND c.section = :section")
	void deleteByDeckIdAndCardIdAndSection(@Param("deckId") Long deckId, @Param("cardId") Long cardId,
			@Param("section") String section);

	@Modifying
	@Query("DELETE FROM CardInDeckEntity c WHERE c.deckId = :deckId AND c.cardId = :cardId AND c.section = :section "
			+ "AND c.finish = :finish")
	void deleteByDeckIdAndCardIdAndSectionAndFinish(@Param("deckId") Long deckId, @Param("cardId") Long cardId,
			@Param("section") String section, @Param("finish") String finish);

	/**
	 * Bulk delete. A JPQL statement is used instead of a derived delete because
	 * the derived variant loads every row and relies on the persistence context
	 * flush, which is fragile inside a larger update.
	 */
	@Modifying
	@Query("DELETE FROM CardInDeckEntity c WHERE c.deckId = :deckId")
	void deleteByDeckId(@Param("deckId") Long deckId);

	boolean existsByDeckIdAndCardIdAndSection(Long deckId, Long cardId, String section);

	boolean existsByDeckIdAndCardIdAndSectionAndFinish(Long deckId, Long cardId, String section, String finish);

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
