package com.deckbuilder.mtgdeckbuilder.infrastructure;

import com.deckbuilder.mtgdeckbuilder.infrastructure.model.TaggingRunItemEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface TaggingRunItemRepository extends JpaRepository<TaggingRunItemEntity, UUID> {
	@Query("""
			SELECT item FROM TaggingRunItemEntity item
			WHERE item.runId = :runId AND (:outcome IS NULL OR item.outcome = :outcome)
			ORDER BY item.createdAt, item.id
			""")
	Page<TaggingRunItemEntity> search(@Param("runId") UUID runId, @Param("outcome") String outcome,
			Pageable pageable);
}
