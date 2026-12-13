package com.deckbuilder.mtgdeckbuilder.contract;

import com.deckbuilder.apigenerator.openapi.api.model.NotificationDTO;
import com.deckbuilder.mtgdeckbuilder.application.NotificationService;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.CurrentActorProvider;
import com.deckbuilder.mtgdeckbuilder.model.Actor;
import com.deckbuilder.mtgdeckbuilder.model.Notification;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("Notification Controller Tests")
class NotificationControllerTest {

	@Mock
	private NotificationService notificationService;

	@Mock
	private CurrentActorProvider currentActorProvider;

	@InjectMocks
	private NotificationController controller;

	private static final Actor ACTOR = new Actor(5L, "demo", false);

	@Test
	@DisplayName("Should list the caller's notifications")
	void shouldListNotifications() {
		// Given
		final Notification notification = Notification.builder()
			.id(1L)
			.userId(5L)
			.deckId(9L)
			.deckName("Krenko")
			.type("deck_approved")
			.note("Nice")
			.createdAt(LocalDateTime.now())
			.build();
		when(this.currentActorProvider.requireActor()).thenReturn(ACTOR);
		when(this.notificationService.list(5L)).thenReturn(List.of(notification));

		// When
		final var response = this.controller.listNotifications();

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody()).singleElement().satisfies(dto -> {
			assertThat(dto.getId()).isEqualTo(1);
			assertThat(dto.getDeck_id()).isEqualTo(9);
			assertThat(dto.getDeck_name()).isEqualTo("Krenko");
			assertThat(dto.getType()).isEqualTo(NotificationDTO.Type.DECK_APPROVED);
			assertThat(dto.getNote()).isEqualTo("Nice");
		});
	}

	@Test
	@DisplayName("Should map a notification without a deck")
	void shouldMapNotificationWithoutDeck() {
		when(this.currentActorProvider.requireActor()).thenReturn(ACTOR);
		when(this.notificationService.list(5L)).thenReturn(List.of(Notification.builder()
			.id(2L)
			.userId(5L)
			.type("deck_rejected")
			.createdAt(LocalDateTime.now())
			.build()));

		final var response = this.controller.listNotifications();

		assertThat(response.getBody()).singleElement()
			.satisfies(dto -> assertThat(dto.getDeck_id()).isNull());
	}

	@Test
	@DisplayName("Should mark one notification read for the caller")
	void shouldMarkNotificationRead() {
		when(this.currentActorProvider.requireActor()).thenReturn(ACTOR);

		final var response = this.controller.markNotificationRead(3);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
		verify(this.notificationService).markRead(3L, 5L);
	}

	@Test
	@DisplayName("Should mark all notifications read for the caller")
	void shouldMarkAllNotificationsRead() {
		when(this.currentActorProvider.requireActor()).thenReturn(ACTOR);

		final var response = this.controller.markAllNotificationsRead();

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
		verify(this.notificationService).markAllRead(5L);
	}
}
