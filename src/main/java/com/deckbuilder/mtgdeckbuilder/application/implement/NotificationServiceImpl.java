package com.deckbuilder.mtgdeckbuilder.application.implement;

import com.deckbuilder.mtgdeckbuilder.application.NotificationService;
import com.deckbuilder.mtgdeckbuilder.infrastructure.DeckNotificationRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckNotificationEntity;
import com.deckbuilder.mtgdeckbuilder.model.DeckReviewDecision;
import com.deckbuilder.mtgdeckbuilder.model.Notification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class NotificationServiceImpl implements NotificationService {
	private final DeckNotificationRepository repository;

	public NotificationServiceImpl(DeckNotificationRepository repository) {
		this.repository = repository;
	}

	@Override
	@Transactional
	public void notifyReview(Long userId, Long deckId, DeckReviewDecision decision, String note) {
		final DeckNotificationEntity entity = new DeckNotificationEntity();
		entity.setUserId(userId);
		entity.setDeckId(deckId);
		entity.setType(decision == DeckReviewDecision.APPROVE ? "deck_approved" : "deck_rejected");
		entity.setNote(note);
		entity.setCreatedAt(LocalDateTime.now());
		this.repository.save(entity);
	}

	@Override
	@Transactional(readOnly = true)
	public List<Notification> list(Long userId) {
		return this.repository.findForUser(userId).stream()
			.map(row -> Notification.builder()
				.id(row.getId())
				.userId(userId)
				.deckId(row.getDeckId())
				.deckName(row.getDeckName())
				.type(row.getType())
				.note(row.getNote())
				.createdAt(row.getCreatedAt())
				.readAt(row.getReadAt())
				.build())
			.toList();
	}

	@Override
	@Transactional
	public void markRead(Long id, Long userId) {
		this.repository.findByIdAndUserId(id, userId).ifPresent(entity -> {
			if (entity.getReadAt() == null) {
				entity.setReadAt(LocalDateTime.now());
				this.repository.save(entity);
			}
		});
	}

	@Override
	@Transactional
	public void markAllRead(Long userId) {
		this.repository.markAllRead(userId, LocalDateTime.now());
	}
}
