package com.deckbuilder.mtgdeckbuilder.application;

import com.deckbuilder.mtgdeckbuilder.model.DeckReviewDecision;
import com.deckbuilder.mtgdeckbuilder.model.Notification;

import java.util.List;

public interface NotificationService {
	void notifyReview(Long userId, Long deckId, DeckReviewDecision decision, String note);

	List<Notification> list(Long userId);

	void markRead(Long id, Long userId);

	void markAllRead(Long userId);
}
