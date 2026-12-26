package com.deckbuilder.mtgdeckbuilder.infrastructure;

import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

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
	 * Paginated printings sharing an oracle identity. The current printing is kept
	 * when obsolete; other obsolete printings stay hidden.
	 */
	@Query(value = """
			SELECT c.*
			FROM cards c
			LEFT JOIN sets s ON s.id = c.set_id
			WHERE c.oracle_id = :oracleId
			  AND (c.is_obsolete = FALSE OR c.id = :currentId)
			  AND (:searchPattern = '%' OR
			       LOWER(COALESCE(c.collector_number, '')) LIKE :searchPattern ESCAPE '\\'
			       OR LOWER(COALESCE(s.name, '')) LIKE :searchPattern ESCAPE '\\'
			       OR LOWER(COALESCE(s.code, '')) LIKE :searchPattern ESCAPE '\\')
			ORDER BY s.released_at DESC NULLS LAST,
			         COALESCE(c.collector_number, '') COLLATE "C" ASC,
			         c.id ASC
			""", countQuery = """
			SELECT COUNT(*)
			FROM cards c
			LEFT JOIN sets s ON s.id = c.set_id
			WHERE c.oracle_id = :oracleId
			  AND (c.is_obsolete = FALSE OR c.id = :currentId)
			  AND (:searchPattern = '%' OR
			       LOWER(COALESCE(c.collector_number, '')) LIKE :searchPattern ESCAPE '\\'
			       OR LOWER(COALESCE(s.name, '')) LIKE :searchPattern ESCAPE '\\'
			       OR LOWER(COALESCE(s.code, '')) LIKE :searchPattern ESCAPE '\\')
			""", nativeQuery = true)
	Page<CardEntity> findPrintingsByOracleId(@Param("oracleId") UUID oracleId,
			@Param("currentId") Long currentId, @Param("searchPattern") String searchPattern, Pageable pageable);
}
