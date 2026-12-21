package com.deckbuilder.mtgdeckbuilder.contract;

import com.deckbuilder.apigenerator.openapi.api.NotificationsApi;
import com.deckbuilder.apigenerator.openapi.api.model.NotificationDTO;
import com.deckbuilder.mtgdeckbuilder.application.NotificationService;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.CurrentActorProvider;
import com.deckbuilder.mtgdeckbuilder.model.Actor;
import com.deckbuilder.mtgdeckbuilder.model.Notification;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@RequiredArgsConstructor
public class NotificationController implements NotificationsApi {
	private final NotificationService notificationService;
	private final CurrentActorProvider currentActorProvider;

	@Override
	public ResponseEntity<List<NotificationDTO>> listNotifications() {
		final Actor actor = this.currentActorProvider.requireActor();
		final List<NotificationDTO> notifications = this.notificationService.list(actor.userId())
			.stream()
			.map(NotificationController::toDto)
			.toList();
		return ResponseEntity.ok(notifications);
	}

	@Override
	public ResponseEntity<Void> markNotificationRead(Integer id) {
		final Actor actor = this.currentActorProvider.requireActor();
		this.notificationService.markRead(id.longValue(), actor.userId());
		return ResponseEntity.noContent().build();
	}

	@Override
	public ResponseEntity<Void> markAllNotificationsRead() {
		final Actor actor = this.currentActorProvider.requireActor();
		this.notificationService.markAllRead(actor.userId());
		return ResponseEntity.noContent().build();
	}

	private static NotificationDTO toDto(Notification notification) {
		return NotificationDTO.builder()
			.id(notification.getId() != null ? notification.getId().intValue() : null)
			.deck_id(notification.getDeckId() != null ? notification.getDeckId().intValue() : null)
			.deck_name(notification.getDeckName())
			.type("deck_approved".equals(notification.getType())
				? NotificationDTO.Type.DECK_APPROVED
				: NotificationDTO.Type.DECK_REJECTED)
			.note(notification.getNote())
			.created_at(notification.getCreatedAt())
			.read_at(notification.getReadAt())
			.build();
	}
}
