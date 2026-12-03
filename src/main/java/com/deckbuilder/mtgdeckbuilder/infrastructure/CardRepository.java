package com.deckbuilder.mtgdeckbuilder.infrastructure;

import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

/**
 * Basic JPA repository for CardEntity with simple query methods.
 * Complex searches are handled by CardRepositoryCustom interface.
 */
@Repository
public interface CardRepository extends JpaRepository<CardEntity, Long>, CardRepositoryCustom {

	/**
	 * Find cards the current Scryfall bulk still contains, newest import first.
	 */
	Page<CardEntity> findByIsObsoleteFalse(Pageable pageable);

	/**
	 * Find cards by collector number
	 */
	List<CardEntity> findByCollectorNumber(String collectorNumber);

	/**
	 * Find cards by name and set
	 */
	List<CardEntity> findByNameAndCardSetId(String name, Long cardSetId);

	/**
	 * Printings sharing an oracle identity. The current printing is kept even
	 * when it is obsolete; every other obsolete printing is hidden.
	 */
	@Query("""
			SELECT c FROM CardEntity c
			WHERE c.oracleId = :oracleId
			  AND (c.isObsolete = false OR c.id = :currentId)
			""")
	List<CardEntity> findPrintingsByOracleId(@Param("oracleId") UUID oracleId,
			@Param("currentId") Long currentId);
}