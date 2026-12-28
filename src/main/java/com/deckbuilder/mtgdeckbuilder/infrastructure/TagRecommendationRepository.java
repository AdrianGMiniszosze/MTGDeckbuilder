package com.deckbuilder.mtgdeckbuilder.infrastructure;

import com.deckbuilder.mtgdeckbuilder.infrastructure.model.TagRecommendationEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;
import jakarta.persistence.LockModeType;

import java.util.UUID;

@Repository
public interface TagRecommendationRepository extends JpaRepository<TagRecommendationEntity, UUID> {
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("SELECT recommendation FROM TagRecommendationEntity recommendation WHERE recommendation.id = :id")
	java.util.Optional<TagRecommendationEntity> findByIdForUpdate(@Param("id") UUID id);

	@Query("""
			SELECT recommendation FROM TagRecommendationEntity recommendation
			WHERE (:status IS NULL OR recommendation.status = :status)
			  AND (:confidence IS NULL OR recommendation.confidence = :confidence)
			  AND (:tagId IS NULL OR recommendation.tagId = :tagId)
			  AND (:oracleId IS NULL OR recommendation.oracleId = :oracleId)
			  AND (:runId IS NULL OR recommendation.runId = :runId)
			ORDER BY recommendation.createdAt DESC, recommendation.id
			""")
	Page<TagRecommendationEntity> search(@Param("status") String status,
			@Param("confidence") String confidence, @Param("tagId") UUID tagId,
			@Param("oracleId") UUID oracleId, @Param("runId") UUID runId, Pageable pageable);

	@Modifying
	@Query("""
			UPDATE TagRecommendationEntity recommendation
			SET recommendation.status = 'superseded'
			WHERE recommendation.status = 'pending'
			  AND recommendation.oracleId = :oracleId
			""")
	int supersedePendingOracle(@Param("oracleId") UUID oracleId);

	@Modifying
	@Query("""
			UPDATE TagRecommendationEntity recommendation
			SET recommendation.status = 'superseded'
			WHERE recommendation.status = 'pending'
			  AND recommendation.fallbackCardId = :cardId
			""")
	int supersedePendingFallback(@Param("cardId") Long cardId);

	@Modifying
	@Query("""
			UPDATE TagRecommendationEntity recommendation
			SET recommendation.status = 'superseded'
			WHERE recommendation.status = 'pending'
			  AND recommendation.tagId = :tagId
			""")
	int supersedePendingByTagId(@Param("tagId") UUID tagId);
}
