package com.deckbuilder.mtgdeckbuilder.infrastructure.security;

import com.deckbuilder.mtgdeckbuilder.application.AuthEmailSender;
import com.deckbuilder.mtgdeckbuilder.model.AccountActionPurpose;
import com.deckbuilder.mtgdeckbuilder.model.AuthEmailMessageType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailSendException;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("Authentication Email Outbox Worker Tests")
class AuthEmailOutboxWorkerTest {

	@Test
	@DisplayName("Should renew remaining leases and keep processing when failure persistence cannot find the row")
	void shouldRenewLeasesAndIsolateMissingFailurePersistence() {
		final AuthEmailOutboxClaimService claimService = mock(AuthEmailOutboxClaimService.class);
		final AuthEmailOutboxStateService stateService = mock(AuthEmailOutboxStateService.class);
		final AuthEmailOutboxTokenCipher tokenCipher = mock(AuthEmailOutboxTokenCipher.class);
		final AuthEmailSender emailSender = mock(AuthEmailSender.class);
		final AuthEmailDeliveryMetrics metrics = mock(AuthEmailDeliveryMetrics.class);
		final AuthEmailOutboxDelivery first = new AuthEmailOutboxDelivery(1L,
				AuthEmailMessageType.VERIFICATION, AccountActionPurpose.EMAIL_VERIFICATION,
				"first@example.test", "bytes".getBytes(StandardCharsets.UTF_8), 1, true);
		final AuthEmailOutboxDelivery second = new AuthEmailOutboxDelivery(2L,
				AuthEmailMessageType.EMAIL_CHANGE_CONFIRMATION, AccountActionPurpose.EMAIL_CHANGE,
				"second@example.test", "bytes".getBytes(StandardCharsets.UTF_8), 0, false);
		final AuthEmailOutboxDelivery third = new AuthEmailOutboxDelivery(3L,
				AuthEmailMessageType.EMAIL_CHANGE_NOTICE, AccountActionPurpose.EMAIL_CHANGE,
				"third@example.test", null, 0, false);
		when(claimService.claimDue()).thenReturn(List.of(first, second, third));
		when(tokenCipher.decrypt(any())).thenReturn("raw-token");
		doThrow(new MailSendException("smtp down")).when(emailSender)
				.sendVerification("first@example.test", "raw-token");
		doThrow(new IllegalStateException("missing row")).when(stateService).failed(1L, true);
		final AuthEmailOutboxWorker worker = new AuthEmailOutboxWorker(claimService, stateService, tokenCipher,
				emailSender, metrics);

		worker.processDueMessages();

		@SuppressWarnings("unchecked")
		final ArgumentCaptor<List<Long>> renewed = ArgumentCaptor.forClass(List.class);
		verify(stateService, org.mockito.Mockito.times(3)).renewLeases(renewed.capture());
		assertThat(renewed.getAllValues()).containsExactly(List.of(1L, 2L, 3L), List.of(2L, 3L), List.of(3L));
		verify(stateService).failed(1L, true);
		verify(stateService).delivered(2L);
		verify(stateService).delivered(3L);
		verify(metrics).deliveryFailed(AccountActionPurpose.EMAIL_VERIFICATION);
		verify(emailSender).sendEmailChange("second@example.test", "raw-token");
		verify(emailSender).sendEmailChangeNotice("third@example.test");
		verify(emailSender, never()).sendPasswordReset(anyString(), anyString());
	}

	@Test
	@DisplayName("Should send password reset messages and record normal failures without depending on state persistence")
	void shouldSendPasswordResetAndRecordFailure() {
		final AuthEmailOutboxClaimService claimService = mock(AuthEmailOutboxClaimService.class);
		final AuthEmailOutboxStateService stateService = mock(AuthEmailOutboxStateService.class);
		final AuthEmailOutboxTokenCipher tokenCipher = mock(AuthEmailOutboxTokenCipher.class);
		final AuthEmailSender emailSender = mock(AuthEmailSender.class);
		final AuthEmailDeliveryMetrics metrics = mock(AuthEmailDeliveryMetrics.class);
		final AuthEmailOutboxDelivery first = new AuthEmailOutboxDelivery(10L,
				AuthEmailMessageType.PASSWORD_RESET, AccountActionPurpose.PASSWORD_RESET,
				"reset@example.test", "bytes".getBytes(StandardCharsets.UTF_8), 0, false);
		final AuthEmailOutboxDelivery second = new AuthEmailOutboxDelivery(11L,
				AuthEmailMessageType.PASSWORD_RESET, AccountActionPurpose.PASSWORD_RESET,
				"fail@example.test", "bytes".getBytes(StandardCharsets.UTF_8), 0, false);
		when(claimService.claimDue()).thenReturn(List.of(first, second));
		when(tokenCipher.decrypt(any())).thenReturn("reset-token");
		doThrow(new MailSendException("smtp down")).when(emailSender)
				.sendPasswordReset("fail@example.test", "reset-token");
		final AuthEmailOutboxWorker worker = new AuthEmailOutboxWorker(claimService, stateService, tokenCipher,
				emailSender, metrics);

		worker.processDueMessages();

		final var order = inOrder(emailSender, stateService);
		order.verify(emailSender).sendPasswordReset("reset@example.test", "reset-token");
		order.verify(stateService).delivered(10L);
		order.verify(emailSender).sendPasswordReset("fail@example.test", "reset-token");
		order.verify(stateService).failed(11L, false);
		verify(metrics).deliveryFailed(AccountActionPurpose.PASSWORD_RESET);
		verify(stateService, org.mockito.Mockito.times(2)).renewLeases(any());
	}
}
