package com.deckbuilder.mtgdeckbuilder.integration;

import com.deckbuilder.mtgdeckbuilder.application.AuthEmailOutbox;
import com.deckbuilder.mtgdeckbuilder.infrastructure.AuthEmailOutboxRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.AuthEmailOutboxClaimService;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.AuthEmailOutboxWorker;
import com.deckbuilder.mtgdeckbuilder.model.AuthEmailMessageType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("Authentication Email Outbox Lease Integration Tests")
@TestPropertySource(properties = {
		"app.security.email.outbox.poll-delay=PT1H",
		"app.security.email.outbox.lease-duration=PT5S",
		"app.security.email.outbox.batch-size=2",
		"app.security.email.outbox.max-attempts=4",
		"app.security.email.outbox.initial-retry-delay=PT1S",
		"app.security.email.outbox.maximum-retry-delay=PT4S"
})
class AuthEmailOutboxLeaseIntegrationTest extends PostgresIntegrationTest {
	@Autowired
	private AuthEmailOutbox outbox;
	@Autowired
	private AuthEmailOutboxRepository repository;
	@Autowired
	private AuthEmailOutboxClaimService claimService;
	@Autowired
	private AuthEmailOutboxWorker worker;

	@MockitoBean
	private JavaMailSender mailSender;
	@MockitoBean
	private Clock clock;

	private final AtomicReference<Instant> currentInstant = new AtomicReference<>(Instant.parse("2026-12-29T10:00:00Z"));

	@BeforeEach
	void configureClock() {
		when(this.clock.instant()).thenAnswer(invocation -> this.currentInstant.get());
		when(this.clock.getZone()).thenReturn(ZoneOffset.UTC);
		when(this.clock.millis()).thenAnswer(invocation -> this.currentInstant.get().toEpochMilli());
	}

	@AfterEach
	void cleanUp() {
		this.repository.deleteAll();
	}

	@Test
	@DisplayName("Should renew remaining leases so a slow batch is never reclaimed in flight")
	void shouldRenewLeasesAndPreventDuplicateClaimDuringSlowBatch() throws Exception {
		this.outbox.enqueue(AuthEmailMessageType.EMAIL_CHANGE_NOTICE, "first@example.test", null);
		this.outbox.enqueue(AuthEmailMessageType.EMAIL_CHANGE_NOTICE, "second@example.test", null);
		final AtomicInteger sends = new AtomicInteger();
		final CountDownLatch secondSendEntered = new CountDownLatch(1);
		final CountDownLatch releaseSecondSend = new CountDownLatch(1);
		doAnswer(invocation -> {
			final int call = sends.incrementAndGet();
			this.currentInstant.set(this.currentInstant.get().plusSeconds(3));
			if (call == 2) {
				secondSendEntered.countDown();
				releaseSecondSend.await(3, TimeUnit.SECONDS);
			}
			return null;
		}).when(this.mailSender).send(any(SimpleMailMessage.class));
		final AtomicReference<Throwable> workerFailure = new AtomicReference<>();
		final Thread workerThread = new Thread(() -> {
			try {
				this.worker.processDueMessages();
			} catch (Throwable throwable) {
				workerFailure.set(throwable);
			}
		});
		workerThread.start();
		try {
			assertThat(secondSendEntered.await(3, TimeUnit.SECONDS)).isTrue();
			assertThat(this.claimService.claimDue()).isEmpty();
		} finally {
			releaseSecondSend.countDown();
			workerThread.join(3000);
		}

		assertThat(workerFailure.get()).isNull();
		assertThat(this.repository.findAll()).isEmpty();
		verify(this.mailSender, times(2)).send(any(SimpleMailMessage.class));
	}
}
