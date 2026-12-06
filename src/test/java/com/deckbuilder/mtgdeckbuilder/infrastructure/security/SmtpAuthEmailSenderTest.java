package com.deckbuilder.mtgdeckbuilder.infrastructure.security;

import com.deckbuilder.mtgdeckbuilder.infrastructure.security.SmtpAuthEmailSender;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

@DisplayName("SMTP Auth Email Sender Tests")
class SmtpAuthEmailSenderTest {

	@Test
	@DisplayName("Should send a verification email with a frontend deep link")
	void shouldSendVerification() {
		final JavaMailSender mailSender = mock(JavaMailSender.class);
		final AuthEmailProperties properties = new AuthEmailProperties();
		properties.setFrom("security@example.com");
		properties.setFrontendBaseUrl("https://app.example.com/");
		properties.setVerificationPath("verify-email");
		final SmtpAuthEmailSender sender = new SmtpAuthEmailSender(mailSender, properties);

		sender.sendVerification("jane@example.com", "raw-token");

		final SimpleMailMessage message = capture(mailSender);
		assertThat(message.getFrom()).isEqualTo("security@example.com");
		assertThat(message.getTo()).containsExactly("jane@example.com");
		assertThat(message.getSubject()).contains("Verify");
		assertThat(message.getText()).contains("https://app.example.com/verify-email#token=raw-token")
				.contains("POST /auth/verify-email").contains("\"verification_token\":\"raw-token\"");
	}

	@Test
	@DisplayName("Should send a password reset email")
	void shouldSendPasswordReset() {
		final JavaMailSender mailSender = mock(JavaMailSender.class);
		final AuthEmailProperties properties = new AuthEmailProperties();
		properties.setFrontendBaseUrl("https://app.example.com");
		properties.setPasswordResetPath("/reset-password");
		final SmtpAuthEmailSender sender = new SmtpAuthEmailSender(mailSender, properties);

		sender.sendPasswordReset("john@example.com", "reset-token");

		final SimpleMailMessage message = capture(mailSender);
		assertThat(message.getTo()).containsExactly("john@example.com");
		assertThat(message.getSubject()).contains("Reset");
		assertThat(message.getText()).contains("https://app.example.com/reset-password#token=reset-token")
				.contains("POST /auth/password-reset").contains("\"reset_token\":\"reset-token\"")
				.contains("\"new_password\":\"<your new password>\"");
	}

	@Test
	@DisplayName("Should send an email-change confirmation with a frontend deep link")
	void shouldSendEmailChange() {
		final JavaMailSender mailSender = mock(JavaMailSender.class);
		final AuthEmailProperties properties = new AuthEmailProperties();
		properties.setFrontendBaseUrl("https://app.example.com");
		properties.setEmailChangePath("/confirm-email");
		final SmtpAuthEmailSender sender = new SmtpAuthEmailSender(mailSender, properties);

		sender.sendEmailChange("new@example.com", "change-token");

		final SimpleMailMessage message = capture(mailSender);
		assertThat(message.getTo()).containsExactly("new@example.com");
		assertThat(message.getSubject()).contains("Confirm");
		assertThat(message.getText()).contains("https://app.example.com/confirm-email#token=change-token")
				.contains("POST /auth/email/confirm").contains("\"change_token\":\"change-token\"");
	}

	@Test
	@DisplayName("Should notify the old address without leaking the new one")
	void shouldSendEmailChangeNotice() {
		final JavaMailSender mailSender = mock(JavaMailSender.class);
		final AuthEmailProperties properties = new AuthEmailProperties();
		final SmtpAuthEmailSender sender = new SmtpAuthEmailSender(mailSender, properties);

		sender.sendEmailChangeNotice("old@example.com");

		final SimpleMailMessage message = capture(mailSender);
		assertThat(message.getTo()).containsExactly("old@example.com");
		assertThat(message.getSubject()).contains("email change");
		assertThat(message.getText()).doesNotContain("new@example.com")
				.contains("change your password immediately");
	}

	private static SimpleMailMessage capture(JavaMailSender sender) {
		final ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
		verify(sender).send(captor.capture());
		return captor.getValue();
	}
}
