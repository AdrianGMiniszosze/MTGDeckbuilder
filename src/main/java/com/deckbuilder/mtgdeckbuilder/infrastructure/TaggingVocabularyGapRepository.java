package com.deckbuilder.mtgdeckbuilder.infrastructure;

import com.deckbuilder.mtgdeckbuilder.infrastructure.model.TaggingVocabularyGapEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface TaggingVocabularyGapRepository extends JpaRepository<TaggingVocabularyGapEntity, UUID> {
	@Query("""
			SELECT gap FROM TaggingVocabularyGapEntity gap
			WHERE (:runId IS NULL OR gap.runId = :runId)
			  AND (:oracleId IS NULL OR gap.oracleId = :oracleId)
			ORDER BY gap.createdAt DESC, gap.id
			""")
	Page<TaggingVocabularyGapEntity> search(@Param("runId") UUID runId,
			@Param("oracleId") UUID oracleId, Pageable pageable);
}
