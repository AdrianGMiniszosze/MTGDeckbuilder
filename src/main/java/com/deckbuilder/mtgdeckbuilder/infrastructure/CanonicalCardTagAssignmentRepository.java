package com.deckbuilder.mtgdeckbuilder.infrastructure;

import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CanonicalCardTagAssignmentEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface CanonicalCardTagAssignmentRepository
		extends JpaRepository<CanonicalCardTagAssignmentEntity, UUID> {
	List<CanonicalCardTagAssignmentEntity> findAllByOracleIdOrderByTagId(UUID oracleId);

	List<CanonicalCardTagAssignmentEntity> findAllByFallbackCardIdOrderByTagId(Long cardId);

	List<CanonicalCardTagAssignmentEntity> findAllByTagId(UUID tagId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Optional<CanonicalCardTagAssignmentEntity> findByTagIdAndOracleId(UUID tagId, UUID oracleId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Optional<CanonicalCardTagAssignmentEntity> findByTagIdAndFallbackCardId(UUID tagId, Long cardId);

	@Query("SELECT assignment FROM CanonicalCardTagAssignmentEntity assignment WHERE assignment.tagId = :tagId AND assignment.oracleId = :oracleId")
	List<CanonicalCardTagAssignmentEntity> findAllByTagAndOracleForUpdate(@Param("tagId") UUID tagId,
			@Param("oracleId") UUID oracleId);

	@Query("SELECT assignment FROM CanonicalCardTagAssignmentEntity assignment WHERE assignment.tagId = :tagId AND assignment.fallbackCardId = :cardId")
	List<CanonicalCardTagAssignmentEntity> findAllByTagAndFallbackForUpdate(@Param("tagId") UUID tagId,
			@Param("cardId") Long cardId);
}
