package com.deckbuilder.mtgdeckbuilder.infrastructure;

import com.deckbuilder.mtgdeckbuilder.infrastructure.model.SetEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface SetRepository extends JpaRepository<SetEntity, Long> {
	Optional<SetEntity> findByName(String name);

	@Query("""
			SELECT s FROM SetEntity s
			ORDER BY CASE WHEN s.releasedAt IS NULL THEN 1 ELSE 0 END ASC,
			         s.releasedAt DESC, s.name ASC, s.id ASC
			""")
	Page<SetEntity> findAllOrdered(Pageable pageable);

	/**
	 * Case-insensitive literal substring search on the name or code. The caller
	 * escapes {@code %}, {@code _} and the escape character before building the
	 * pattern, so they are matched literally.
	 */
	@Query("""
			SELECT s FROM SetEntity s
			WHERE LOWER(s.name) LIKE LOWER(:pattern) ESCAPE '\\'
			   OR LOWER(s.code) LIKE LOWER(:pattern) ESCAPE '\\'
			ORDER BY CASE WHEN s.releasedAt IS NULL THEN 1 ELSE 0 END ASC,
			         s.releasedAt DESC, s.name ASC, s.id ASC
			""")
	Page<SetEntity> searchOrdered(@Param("pattern") String pattern, Pageable pageable);
}