package com.deckbuilder.mtgdeckbuilder.infrastructure;

import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CanonicalCardTagEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface CanonicalCardTagRepository extends JpaRepository<CanonicalCardTagEntity, UUID> {

	List<CanonicalCardTagEntity> findAllByStatusAndVisibilityAndMergedIntoIdIsNullOrderByTagKeyAsc(
			String status, String visibility);

	@Query("""
			SELECT tag FROM CanonicalCardTagEntity tag
			WHERE (:family IS NULL OR tag.family = :family)
			  AND (:visibility IS NULL OR tag.visibility = :visibility)
			  AND (:status IS NULL OR tag.status = :status)
			  AND (:query = '' OR lower(tag.label) LIKE lower(:query) ESCAPE '!'
			       OR EXISTS (SELECT key.aliasKey FROM CanonicalCardTagKeyEntity key
			                  WHERE key.tagId = tag.id AND key.aliasKey LIKE :query ESCAPE '!'))
			ORDER BY tag.label, tag.id
			""")
	Page<CanonicalCardTagEntity> search(@Param("query") String query, @Param("family") String family,
			@Param("visibility") String visibility, @Param("status") String status, Pageable pageable);
}
