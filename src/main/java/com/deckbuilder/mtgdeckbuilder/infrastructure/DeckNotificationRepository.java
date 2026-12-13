package com.deckbuilder.mtgdeckbuilder.infrastructure;

import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckNotificationEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface DeckNotificationRepository extends JpaRepository<DeckNotificationEntity, Long> {

	interface NotificationRow {
		Long getId();

		Long getDeckId();

		String getDeckName();

		String getType();

		String getNote();

		LocalDateTime getCreatedAt();

		LocalDateTime getReadAt();
	}

	@Query("""
			SELECT n.id AS id, n.deckId AS deckId, d.name AS deckName, n.type AS type,
			       n.note AS note, n.createdAt AS createdAt, n.readAt AS readAt
			FROM DeckNotificationEntity n LEFT JOIN DeckEntity d ON d.id = n.deckId
			WHERE n.userId = :userId
			ORDER BY n.createdAt DESC, n.id DESC
			""")
	List<NotificationRow> findForUser(@Param("userId") Long userId);

	Optional<DeckNotificationEntity> findByIdAndUserId(Long id, Long userId);

	@Modifying
	@Query("""
			UPDATE DeckNotificationEntity n SET n.readAt = :now
			WHERE n.userId = :userId AND n.readAt IS NULL
			""")
	int markAllRead(@Param("userId") Long userId, @Param("now") LocalDateTime now);
}
