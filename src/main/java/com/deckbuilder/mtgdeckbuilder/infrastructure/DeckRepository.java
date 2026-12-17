package com.deckbuilder.mtgdeckbuilder.infrastructure;

import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface DeckRepository extends JpaRepository<DeckEntity, Long> {
	Page<DeckEntity> findByUserId(Long userId, Pageable pageable);
	List<DeckEntity> findByFormatId(Long formatId);

	@Query("SELECT d.status FROM DeckEntity d WHERE d.id = :id")
	java.util.Optional<String> findStatusById(@Param("id") Long id);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("SELECT d FROM DeckEntity d WHERE d.id = :id")
	java.util.Optional<DeckEntity> findByIdForUpdate(@Param("id") Long id);

	boolean existsByFolderId(Long folderId);

	@Query("""
			SELECT d FROM DeckEntity d
			LEFT JOIN FETCH d.coverCard
			WHERE (:admin = TRUE
			       OR d.userId = :viewerId
			       OR (d.status = 'published' AND d.isPrivate = FALSE))
			  AND (:userId IS NULL OR d.userId = :userId)
			  AND (:formatId IS NULL OR d.formatId = :formatId)
			  AND (:status IS NULL OR d.status = :status)
			""")
	Page<DeckEntity> searchVisible(@Param("userId") Long userId, @Param("formatId") Long formatId,
			@Param("status") String status, @Param("viewerId") Long viewerId, @Param("admin") boolean admin,
			Pageable pageable);

	@Query("""
			SELECT d FROM DeckEntity d
			LEFT JOIN FETCH d.coverCard
			WHERE (:admin = TRUE
			       OR d.userId = :viewerId
			       OR (d.status = 'published' AND d.isPrivate = FALSE))
			  AND (:userId IS NULL OR d.userId = :userId)
			  AND (:formatId IS NULL OR d.formatId = :formatId)
			  AND (:status IS NULL OR d.status = :status)
			  AND LOWER(d.name) LIKE :namePattern ESCAPE '\\'
			""")
	Page<DeckEntity> searchVisibleWithName(@Param("userId") Long userId, @Param("formatId") Long formatId,
			@Param("status") String status, @Param("namePattern") String namePattern,
			@Param("viewerId") Long viewerId, @Param("admin") boolean admin, Pageable pageable);
}