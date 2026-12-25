package com.deckbuilder.mtgdeckbuilder.infrastructure;

import com.deckbuilder.mtgdeckbuilder.infrastructure.model.TaggingRunEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface TaggingRunRepository extends JpaRepository<TaggingRunEntity, UUID> {
	@Query("""
			SELECT run FROM TaggingRunEntity run
			WHERE (:status IS NULL OR run.status = :status)
			  AND (:mode IS NULL OR run.mode = :mode)
			ORDER BY run.startedAt DESC, run.id
			""")
	Page<TaggingRunEntity> search(@Param("status") String status, @Param("mode") String mode, Pageable pageable);
}
