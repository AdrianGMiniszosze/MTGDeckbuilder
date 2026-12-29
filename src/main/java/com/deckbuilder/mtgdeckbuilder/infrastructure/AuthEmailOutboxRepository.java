package com.deckbuilder.mtgdeckbuilder.infrastructure;

import com.deckbuilder.mtgdeckbuilder.infrastructure.model.AuthEmailOutboxEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.AuthEmailOutboxStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

@Repository
public interface AuthEmailOutboxRepository extends JpaRepository<AuthEmailOutboxEntity, Long> {

	@Query(value = """
			SELECT *
			FROM auth_email_outbox
			WHERE status IN ('PENDING', 'PROCESSING')
			  AND next_attempt_at <= :now
			  AND (token_expires_at IS NULL OR token_expires_at > :now)
			  AND (locked_until IS NULL OR locked_until <= :now)
			ORDER BY next_attempt_at, id
			LIMIT :batchSize
			FOR UPDATE SKIP LOCKED
			""", nativeQuery = true)
	List<AuthEmailOutboxEntity> lockDueBatch(@Param("now") LocalDateTime now,
			@Param("batchSize") int batchSize);

	@Query(value = """
			SELECT *
			FROM auth_email_outbox
			WHERE status IN ('PENDING', 'PROCESSING')
			  AND token_expires_at <= :now
			  AND (locked_until IS NULL OR locked_until <= :now)
			ORDER BY token_expires_at, id
			LIMIT :batchSize
			FOR UPDATE SKIP LOCKED
			""", nativeQuery = true)
	List<AuthEmailOutboxEntity> lockExpiredTokenMessages(@Param("now") LocalDateTime now,
			@Param("batchSize") int batchSize);

	@Modifying
	@Query("""
			UPDATE AuthEmailOutboxEntity e
			SET e.lockedUntil = :lockedUntil
			WHERE e.id IN :ids
			  AND e.status = :status
			""")
	int renewLeases(@Param("ids") Collection<Long> ids, @Param("status") AuthEmailOutboxStatus status,
			@Param("lockedUntil") LocalDateTime lockedUntil);

	@Modifying
	@Query("DELETE FROM AuthEmailOutboxEntity e WHERE e.status = :status AND e.createdAt < :cutoff")
	int deleteByStatusAndCreatedAtBefore(@Param("status") AuthEmailOutboxStatus status,
			@Param("cutoff") LocalDateTime cutoff);
}
