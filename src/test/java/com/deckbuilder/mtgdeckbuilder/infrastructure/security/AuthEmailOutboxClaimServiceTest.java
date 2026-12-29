package com.deckbuilder.mtgdeckbuilder.infrastructure.security;

import com.deckbuilder.mtgdeckbuilder.infrastructure.AuthEmailOutboxRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.AuthEmailOutboxEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.AuthEmailOutboxStatus;
import com.deckbuilder.mtgdeckbuilder.model.AccountActionPurpose;
import com.deckbuilder.mtgdeckbuilder.model.AuthEmailMessageType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@DisplayName("Authentication Email Outbox Claim Service Tests")
class AuthEmailOutboxClaimServiceTest {
	private static final Instant NOW = Instant.parse("2026-12-29T10:00:00Z");
	private static final LocalDateTime LOCAL_NOW = LocalDateTime.ofInstant(NOW, ZoneOffset.UTC);

	private final AuthEmailOutboxRepository repository = mock(AuthEmailOutboxRepository.class);
	private final AuthEmailDeliveryMetrics metrics = mock(AuthEmailDeliveryMetrics.class);

	private AuthEmailOutboxClaimService service(int maxAttempts) {
		final AuthEmailOutboxProperties properties = new AuthEmailOutboxProperties();
		properties.setLeaseDuration(Duration.ofSeconds(30));
		properties.setMaxAttempts(maxAttempts);
		return new AuthEmailOutboxClaimService(this.repository, properties,
				Clock.fixed(NOW, ZoneOffset.UTC), this.metrics);
	}

	private static AuthEmailOutboxEntity entity(long id, AuthEmailOutboxStatus status, int attempts) {
		final AuthEmailOutboxEntity entity = new AuthEmailOutboxEntity();
		entity.setId(id);
		entity.setMessageType(AuthEmailMessageType.PASSWORD_RESET);
		entity.setPurpose(AccountActionPurpose.PASSWORD_RESET);
		entity.setRecipient("user@example.test");
		entity.setEncryptedToken("token".getBytes(StandardCharsets.UTF_8));
		entity.setTokenExpiresAt(LOCAL_NOW.plusMinutes(10));
		entity.setStatus(status);
		entity.setAttemptCount(attempts);
		entity.setNextAttemptAt(LOCAL_NOW.minusSeconds(1));
		entity.setLockedUntil(status == AuthEmailOutboxStatus.PROCESSING ? LOCAL_NOW.minusSeconds(1) : null);
		entity.setCreatedAt(LOCAL_NOW.minusMinutes(1));
		return entity;
	}

	@Test
	@DisplayName("Should claim a pending row without consuming an attempt")
	void shouldClaimPendingWithoutCountingAttempt() {
		final AuthEmailOutboxEntity pending = entity(1L, AuthEmailOutboxStatus.PENDING, 0);
		when(this.repository.lockExpiredTokenMessages(any(), anyInt())).thenReturn(List.of());
		when(this.repository.lockDueBatch(any(), anyInt())).thenReturn(List.of(pending));

		final List<AuthEmailOutboxDelivery> deliveries = service(4).claimDue();

		assertThat(deliveries).hasSize(1);
		final AuthEmailOutboxDelivery delivery = deliveries.getFirst();
		assertThat(delivery.id()).isEqualTo(1L);
		assertThat(delivery.attemptCount()).isZero();
		assertThat(delivery.attemptCounted()).isFalse();
		assertThat(pending.getStatus()).isEqualTo(AuthEmailOutboxStatus.PROCESSING);
		assertThat(pending.getAttemptCount()).isZero();
		assertThat(pending.getLockedUntil()).isEqualTo(LOCAL_NOW.plusSeconds(30));
		verifyNoInteractions(this.metrics);
	}

	@Test
	@DisplayName("Should count a recovered expired lease once and mark the delivery as already counted")
	void shouldCountRecoveredLeaseOnceAndMarkDelivery() {
		final AuthEmailOutboxEntity reclaimed = entity(2L, AuthEmailOutboxStatus.PROCESSING, 1);
		when(this.repository.lockExpiredTokenMessages(any(), anyInt())).thenReturn(List.of());
		when(this.repository.lockDueBatch(any(), anyInt())).thenReturn(List.of(reclaimed));

		final List<AuthEmailOutboxDelivery> deliveries = service(4).claimDue();

		assertThat(deliveries).hasSize(1);
		assertThat(deliveries.getFirst().attemptCount()).isEqualTo(2);
		assertThat(deliveries.getFirst().attemptCounted()).isTrue();
		assertThat(reclaimed.getAttemptCount()).isEqualTo(2);
		assertThat(reclaimed.getStatus()).isEqualTo(AuthEmailOutboxStatus.PROCESSING);
		assertThat(reclaimed.getLockedUntil()).isEqualTo(LOCAL_NOW.plusSeconds(30));
		verifyNoInteractions(this.metrics);
	}

	@Test
	@DisplayName("Should bury an exhausted recovered lease, scrub payload and record a failure metric")
	void shouldBuryExhaustedRecoveredLeaseWithMetric() {
		final AuthEmailOutboxEntity exhausted = entity(3L, AuthEmailOutboxStatus.PROCESSING, 3);
		when(this.repository.lockExpiredTokenMessages(any(), anyInt())).thenReturn(List.of());
		when(this.repository.lockDueBatch(any(), anyInt())).thenReturn(List.of(exhausted));

		final List<AuthEmailOutboxDelivery> deliveries = service(4).claimDue();

		assertThat(deliveries).isEmpty();
		assertThat(exhausted.getStatus()).isEqualTo(AuthEmailOutboxStatus.DEAD);
		assertThat(exhausted.getAttemptCount()).isEqualTo(4);
		assertThat(exhausted.getRecipient()).isNull();
		assertThat(exhausted.getEncryptedToken()).isNull();
		assertThat(exhausted.getTokenExpiresAt()).isNull();
		assertThat(exhausted.getLockedUntil()).isNull();
		verify(this.metrics).deliveryFailed(AccountActionPurpose.PASSWORD_RESET);
	}

	@Test
	@DisplayName("Should scrub expired token rows before claiming due messages")
	void shouldScrubExpiredTokenRows() {
		final AuthEmailOutboxEntity expired = entity(4L, AuthEmailOutboxStatus.PENDING, 0);
		expired.setTokenExpiresAt(LOCAL_NOW.minusSeconds(1));
		when(this.repository.lockExpiredTokenMessages(any(), anyInt())).thenReturn(List.of(expired));
		when(this.repository.lockDueBatch(any(), anyInt())).thenReturn(List.of());

		final List<AuthEmailOutboxDelivery> deliveries = service(4).claimDue();

		assertThat(deliveries).isEmpty();
		assertThat(expired.getStatus()).isEqualTo(AuthEmailOutboxStatus.DEAD);
		assertThat(expired.getRecipient()).isNull();
		assertThat(expired.getEncryptedToken()).isNull();
		assertThat(expired.getTokenExpiresAt()).isNull();
		assertThat(expired.getLockedUntil()).isNull();
	}
}
