package com.deckbuilder.mtgdeckbuilder.application;

import com.deckbuilder.mtgdeckbuilder.application.implement.NotificationServiceImpl;
import com.deckbuilder.mtgdeckbuilder.infrastructure.DeckNotificationRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckNotificationEntity;
import com.deckbuilder.mtgdeckbuilder.model.DeckReviewDecision;
import com.deckbuilder.mtgdeckbuilder.model.Notification;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Notification Service Tests")
class NotificationServiceImplTest {

	@Mock
	private DeckNotificationRepository repository;

	@InjectMocks
	private NotificationServiceImpl service;

	@Test
	@DisplayName("Should mark only the owner's notification as read")
	void shouldMarkNotificationRead() {
		// Given
		final DeckNotificationEntity entity = new DeckNotificationEntity();
		entity.setId(3L);
		entity.setUserId(5L);
		when(this.repository.findByIdAndUserId(3L, 5L)).thenReturn(Optional.of(entity));

		// When
		this.service.markRead(3L, 5L);

		// Then
		assertThat(entity.getReadAt()).isNotNull();
		verify(this.repository).save(entity);
	}

	@Test
	@DisplayName("Should not save a notification that is already read")
	void shouldNotSaveAlreadyReadNotification() {
		// Given
		final DeckNotificationEntity entity = new DeckNotificationEntity();
		entity.setId(3L);
		entity.setUserId(5L);
		entity.setReadAt(LocalDateTime.now());
		when(this.repository.findByIdAndUserId(3L, 5L)).thenReturn(Optional.of(entity));

		// When
		this.service.markRead(3L, 5L);

		// Then
		verify(this.repository, never()).save(any());
	}

	@Test
	@DisplayName("Should ignore a notification that belongs to someone else")
	void shouldIgnoreForeignNotification() {
		when(this.repository.findByIdAndUserId(3L, 5L)).thenReturn(Optional.empty());

		this.service.markRead(3L, 5L);

		verify(this.repository, never()).save(any());
	}

	@Test
	@DisplayName("Should mark all notifications of the caller as read")
	void shouldMarkAllRead() {
		this.service.markAllRead(5L);

		verify(this.repository).markAllRead(eq(5L), any(LocalDateTime.class));
	}
}
