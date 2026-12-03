package com.deckbuilder.mtgdeckbuilder.infrastructure;

import com.deckbuilder.mtgdeckbuilder.infrastructure.model.SetEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface SetRepository extends JpaRepository<SetEntity, Long> {
	Optional<SetEntity> findByName(String name);

	@Query("""
			SELECT s FROM SetEntity s
			ORDER BY CASE WHEN s.releasedAt IS NULL THEN 1 ELSE 0 END ASC,
			         s.releasedAt DESC, s.name ASC
			""")
	Page<SetEntity> findAllOrdered(Pageable pageable);
}