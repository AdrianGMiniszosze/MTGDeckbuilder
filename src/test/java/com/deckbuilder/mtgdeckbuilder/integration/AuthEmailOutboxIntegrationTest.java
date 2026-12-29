package com.deckbuilder.mtgdeckbuilder.integration;

import com.deckbuilder.mtgdeckbuilder.application.AuthEmailOutbox;
import com.deckbuilder.mtgdeckbuilder.infrastructure.AuthEmailOutboxRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.AuthEmailOutboxEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.AuthEmailOutboxStatus;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.AuthEmailOutboxClaimService;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.AuthEmailOutboxStateService;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.AuthEmailOutboxWorker;
import com.deckbuilder.mtgdeckbuilder.model.AuthEmailMessageType;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDateTime;
import java.time.Clock;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

@DisplayName("Authentication Email Outbox Integration Tests")
@TestPropertySource(properties = {
		"app.security.email.outbox.poll-delay=PT1H",
		"app.security.email.outbox.max-attempts=4",
		"app.security.email.outbox.initial-retry-delay=PT1S",
		"app.security.email.outbox.maximum-retry-delay=PT4S"
})
class AuthEmailOutboxIntegrationTest extends PostgresIntegrationTest {

	@Autowired
	private AuthEmailOutbox outbox;

	@Autowired
	private AuthEmailOutboxRepository repository;

	@Autowired
	private AuthEmailOutboxClaimService claimService;

	@Autowired
	private AuthEmailOutboxWorker worker;

	@Autowired
	private AuthEmailOutboxStateService stateService;

	@Autowired
	private MeterRegistry meterRegistry;

	@MockitoBean
	private JavaMailSender mailSender;

	@AfterEach
	void cleanUp() {
		this.repository.deleteAll();
	}

	@Test
	@DisplayName("Should persist encrypted token, retry transient SMTP failure, then scrub exhausted payload")
	void shouldRetryAndScrubAfterMaximumAttempts() {
		this.outbox.enqueue(AuthEmailMessageType.PASSWORD_RESET, "private@example.test", "unique-bearer-token");
		AuthEmailOutboxEntity queued = this.repository.findAll().getFirst();
		assertThat(queued.getEncryptedToken()).isNotEmpty();
		assertThat(new String(queued.getEncryptedToken(), java.nio.charset.StandardCharsets.UTF_8))
				.doesNotContain("unique-bearer-token");
		assertThat(queued.getTokenExpiresAt()).isNotNull();

		doThrow(new MailSendException("smtp down")).when(this.mailSender).send(any(SimpleMailMessage.class));
		this.worker.processDueMessages();

		queued = this.repository.findById(queued.getId()).orElseThrow();
		assertThat(queued.getStatus()).isEqualTo(AuthEmailOutboxStatus.PENDING);
		assertThat(queued.getAttemptCount()).isEqualTo(1);
		assertThat(queued.getRecipient()).isEqualTo("private@example.test");
		assertThat(this.meterRegistry.get("auth.email.delivery.failure").tag("purpose", "password_reset")
				.counter().count()).isEqualTo(1);

		queued.setNextAttemptAt(LocalDateTime.now(Clock.systemUTC()).minusSeconds(1));
		this.repository.saveAndFlush(queued);
		final LocalDateTime secondFailureAt = LocalDateTime.now(Clock.systemUTC());
		this.worker.processDueMessages();

		queued = this.repository.findById(queued.getId()).orElseThrow();
		assertThat(queued.getStatus()).isEqualTo(AuthEmailOutboxStatus.PENDING);
		assertThat(queued.getAttemptCount()).isEqualTo(2);
		assertThat(queued.getNextAttemptAt()).isAfter(secondFailureAt.plusSeconds(1));
		assertThat(queued.getNextAttemptAt()).isBefore(secondFailureAt.plusSeconds(3));

		queued.setNextAttemptAt(LocalDateTime.now(Clock.systemUTC()).minusSeconds(1));
		this.repository.saveAndFlush(queued);
		final LocalDateTime thirdFailureAt = LocalDateTime.now(Clock.systemUTC());
		this.worker.processDueMessages();

		queued = this.repository.findById(queued.getId()).orElseThrow();
		assertThat(queued.getStatus()).isEqualTo(AuthEmailOutboxStatus.PENDING);
		assertThat(queued.getAttemptCount()).isEqualTo(3);
		assertThat(queued.getNextAttemptAt()).isAfter(thirdFailureAt.plusSeconds(3));
		assertThat(queued.getNextAttemptAt()).isBefore(thirdFailureAt.plusSeconds(5));

		queued.setNextAttemptAt(LocalDateTime.now(Clock.systemUTC()).minusSeconds(1));
		this.repository.saveAndFlush(queued);
		this.worker.processDueMessages();

		queued = this.repository.findById(queued.getId()).orElseThrow();
		assertThat(queued.getStatus()).isEqualTo(AuthEmailOutboxStatus.DEAD);
		assertThat(queued.getAttemptCount()).isEqualTo(4);
		assertThat(queued.getRecipient()).isNull();
		assertThat(queued.getEncryptedToken()).isNull();
		assertThat(queued.getTokenExpiresAt()).isNull();
		verify(this.mailSender, org.mockito.Mockito.times(4)).send(any(SimpleMailMessage.class));
	}

	@Test
	@DisplayName("Should delete successfully delivered messages")
	void shouldDeleteDeliveredMessages() {
		this.outbox.enqueue(AuthEmailMessageType.VERIFICATION, "verified@example.test", "verify-token");

		this.worker.processDueMessages();
		this.worker.processDueMessages();

		assertThat(this.repository.findAll()).isEmpty();
		verify(this.mailSender).send(any(SimpleMailMessage.class));
	}

	@Test
	@DisplayName("Should lease claims and recover them after the lease expires")
	void shouldRecoverAnAbandonedClaimAfterLease() {
		this.outbox.enqueue(AuthEmailMessageType.EMAIL_CHANGE_NOTICE, "old@example.test", null);

		final List<?> claimed = this.claimService.claimDue();
		assertThat(claimed).hasSize(1);
		assertThat(this.claimService.claimDue()).isEmpty();

		AuthEmailOutboxEntity queued = this.repository.findAll().getFirst();
		assertThat(queued.getStatus()).isEqualTo(AuthEmailOutboxStatus.PROCESSING);
		queued.setLockedUntil(LocalDateTime.now(Clock.systemUTC()).minusSeconds(1));
		this.repository.saveAndFlush(queued);

		assertThat(this.claimService.claimDue()).hasSize(1);
		queued = this.repository.findAll().getFirst();
		assertThat(queued.getAttemptCount()).isEqualTo(1);
	}

	@Test
	@DisplayName("Should count expired leases and bury a repeatedly abandoned notice")
	void shouldCountExpiredLeasesUntilDead() {
		this.outbox.enqueue(AuthEmailMessageType.EMAIL_CHANGE_NOTICE, "old@example.test", null);
		assertThat(this.claimService.claimDue()).hasSize(1);

		for (int attempt = 1; attempt < 4; attempt++) {
			AuthEmailOutboxEntity queued = this.repository.findAll().getFirst();
			queued.setLockedUntil(LocalDateTime.now(Clock.systemUTC()).minusSeconds(1));
			this.repository.saveAndFlush(queued);

			assertThat(this.claimService.claimDue()).hasSize(1);
			queued = this.repository.findById(queued.getId()).orElseThrow();
			assertThat(queued.getStatus()).isEqualTo(AuthEmailOutboxStatus.PROCESSING);
			assertThat(queued.getAttemptCount()).isEqualTo(attempt);
		}

		AuthEmailOutboxEntity queued = this.repository.findAll().getFirst();
		queued.setLockedUntil(LocalDateTime.now(Clock.systemUTC()).minusSeconds(1));
		this.repository.saveAndFlush(queued);

		assertThat(this.claimService.claimDue()).isEmpty();
		queued = this.repository.findById(queued.getId()).orElseThrow();
		assertThat(queued.getStatus()).isEqualTo(AuthEmailOutboxStatus.DEAD);
		assertThat(queued.getAttemptCount()).isEqualTo(4);
		assertThat(queued.getRecipient()).isNull();
	}

	@Test
	@DisplayName("Should purge only dead rows older than the retention window")
	void shouldPurgeOldDeadRows() {
		final LocalDateTime now = LocalDateTime.now(Clock.systemUTC());
		this.outbox.enqueue(AuthEmailMessageType.VERIFICATION, "old-dead@example.test", "old-token");
		this.outbox.enqueue(AuthEmailMessageType.VERIFICATION, "fresh-dead@example.test", "fresh-token");
		final List<AuthEmailOutboxEntity> rows = this.repository.findAll();
		final AuthEmailOutboxEntity oldDead = rows.stream()
				.filter(row -> "old-dead@example.test".equals(row.getRecipient())).findFirst().orElseThrow();
		oldDead.setStatus(AuthEmailOutboxStatus.DEAD);
		oldDead.setRecipient(null);
		oldDead.setEncryptedToken(null);
		oldDead.setTokenExpiresAt(null);
		oldDead.setCreatedAt(now.minusDays(8));
		final AuthEmailOutboxEntity freshDead = rows.stream()
				.filter(row -> "fresh-dead@example.test".equals(row.getRecipient())).findFirst().orElseThrow();
		freshDead.setStatus(AuthEmailOutboxStatus.DEAD);
		freshDead.setRecipient(null);
		freshDead.setEncryptedToken(null);
		freshDead.setTokenExpiresAt(null);
		this.repository.saveAllAndFlush(List.of(oldDead, freshDead));

		assertThat(this.stateService.purgeDead()).isEqualTo(1);
		assertThat(this.repository.findById(oldDead.getId())).isEmpty();
		assertThat(this.repository.findById(freshDead.getId())).isPresent();
	}

	@Test
	@DisplayName("Should count a recovered lease failure attempt only once")
	void shouldCountRecoveredLeaseFailureOnlyOnce() {
		this.outbox.enqueue(AuthEmailMessageType.EMAIL_CHANGE_NOTICE, "once@example.test", null);
		assertThat(this.claimService.claimDue()).hasSize(1);
		AuthEmailOutboxEntity queued = this.repository.findAll().getFirst();
		queued.setLockedUntil(LocalDateTime.now(Clock.systemUTC()).minusSeconds(1));
		this.repository.saveAndFlush(queued);
		doThrow(new MailSendException("smtp down")).when(this.mailSender).send(any(SimpleMailMessage.class));
		final double failedBefore = this.meterRegistry
				.counter("auth.email.delivery.failure", "purpose", "email_change").count();

		this.worker.processDueMessages();

		queued = this.repository.findById(queued.getId()).orElseThrow();
		assertThat(queued.getStatus()).isEqualTo(AuthEmailOutboxStatus.PENDING);
		assertThat(queued.getAttemptCount()).isEqualTo(1);
		assertThat(queued.getLockedUntil()).isNull();
		assertThat(this.meterRegistry.counter("auth.email.delivery.failure", "purpose", "email_change").count())
				.isEqualTo(failedBefore + 1);
	}

	@Test
	@DisplayName("Should record a failure metric when an expired lease exhausts attempts")
	void shouldRecordFailureMetricWhenExpiredLeaseExhaustsAttempts() {
		this.outbox.enqueue(AuthEmailMessageType.EMAIL_CHANGE_NOTICE, "exhausted@example.test", null);
		assertThat(this.claimService.claimDue()).hasSize(1);
		AuthEmailOutboxEntity queued = this.repository.findAll().getFirst();
		queued.setAttemptCount(3);
		queued.setLockedUntil(LocalDateTime.now(Clock.systemUTC()).minusSeconds(1));
		this.repository.saveAndFlush(queued);
		final double failedBefore = this.meterRegistry
				.counter("auth.email.delivery.failure", "purpose", "email_change").count();

		this.worker.processDueMessages();

		queued = this.repository.findById(queued.getId()).orElseThrow();
		assertThat(queued.getStatus()).isEqualTo(AuthEmailOutboxStatus.DEAD);
		assertThat(queued.getAttemptCount()).isEqualTo(4);
		assertThat(queued.getRecipient()).isNull();
		assertThat(queued.getEncryptedToken()).isNull();
		assertThat(queued.getTokenExpiresAt()).isNull();
		assertThat(queued.getLockedUntil()).isNull();
		assertThat(this.meterRegistry.counter("auth.email.delivery.failure", "purpose", "email_change").count())
				.isEqualTo(failedBefore + 1);
		verify(this.mailSender, org.mockito.Mockito.never()).send(any(SimpleMailMessage.class));
	}

	@Test
	@DisplayName("Should scrub messages whose action token expired before delivery")
	void shouldScrubExpiredTokenMessages() {
		this.outbox.enqueue(AuthEmailMessageType.VERIFICATION, "expired@example.test", "expired-token");
		assertThat(this.claimService.claimDue()).hasSize(1);
		AuthEmailOutboxEntity queued = this.repository.findAll().getFirst();
		queued.setTokenExpiresAt(LocalDateTime.now(Clock.systemUTC()).minusSeconds(1));
		this.repository.saveAndFlush(queued);

		assertThat(this.claimService.claimDue()).isEmpty();
		queued = this.repository.findById(queued.getId()).orElseThrow();
		assertThat(queued.getStatus()).isEqualTo(AuthEmailOutboxStatus.PROCESSING);

		queued.setLockedUntil(LocalDateTime.now(Clock.systemUTC()).minusSeconds(1));
		this.repository.saveAndFlush(queued);
		assertThat(this.claimService.claimDue()).isEmpty();
		final AuthEmailOutboxEntity expired = this.repository.findById(queued.getId()).orElseThrow();
		assertThat(expired.getStatus()).isEqualTo(AuthEmailOutboxStatus.DEAD);
		assertThat(expired.getRecipient()).isNull();
		assertThat(expired.getEncryptedToken()).isNull();
	}
}
