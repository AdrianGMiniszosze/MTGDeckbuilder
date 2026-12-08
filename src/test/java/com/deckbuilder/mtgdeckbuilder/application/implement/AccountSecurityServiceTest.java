package com.deckbuilder.mtgdeckbuilder.application.implement;

import com.deckbuilder.mtgdeckbuilder.application.AuthEmailSender;
import com.deckbuilder.mtgdeckbuilder.application.UserService;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.AccountDisabledException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.DuplicateUserException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidAccountActionTokenException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidCurrentPasswordException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidUserDataException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.UnauthenticatedException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.UserNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.AuthEmailDeliveryMetrics;
import com.deckbuilder.mtgdeckbuilder.model.AccountActionPurpose;
import com.deckbuilder.mtgdeckbuilder.model.Actor;
import com.deckbuilder.mtgdeckbuilder.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailSendException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("Account Security Service Tests")
class AccountSecurityServiceTest {

	private static final Actor ACTOR = new Actor(7L, "johndoe", false);

	@Mock
	private UserService userService;

	@Mock
	private PasswordHasher passwordHasher;

	@Mock
	private AccountActionTokenService actionTokenService;

	@Mock
	private AuthEmailSender emailSender;

	@Mock
	private AuthEmailDeliveryMetrics emailDeliveryMetrics;

	@InjectMocks
	private AccountSecurityService service;

	private User user;

	@BeforeEach
	void setUp() {
		this.user = User.builder().id(7L).username("johndoe").email("john@example.com")
				.hashedPassword("stored-hash").isActive(true).emailVerifiedAt(java.time.LocalDateTime.now()).build();
	}

	@Test
	@DisplayName("Should change the password after proving the current one")
	void shouldChangePassword() {
		when(this.userService.findById(7L)).thenReturn(Optional.of(this.user));
		when(this.passwordHasher.matches("current-secret", "stored-hash")).thenReturn(true);

		this.service.changePassword(ACTOR, "current-secret", "new-secret-123");

		verify(this.userService).changePassword(7L, "new-secret-123");
	}

	@Test
	@DisplayName("Should reject a wrong or missing current password")
	void shouldRejectWrongCurrentPassword() {
		when(this.userService.findById(7L)).thenReturn(Optional.of(this.user));
		when(this.passwordHasher.matches("wrong", "stored-hash")).thenReturn(false);

		assertThatThrownBy(() -> this.service.changePassword(ACTOR, "wrong", "new-secret-123"))
				.isInstanceOf(InvalidCurrentPasswordException.class);
		assertThatThrownBy(() -> this.service.changePassword(ACTOR, null, "new-secret-123"))
				.isInstanceOf(InvalidCurrentPasswordException.class);
		assertThatThrownBy(() -> this.service.changePassword(ACTOR, " ", "new-secret-123"))
				.isInstanceOf(InvalidCurrentPasswordException.class);
		verify(this.userService, never()).changePassword(any(), any());
	}

	@Test
	@DisplayName("Should reject missing, unknown and disabled callers")
	void shouldRejectUnusableCallers() {
		assertThatThrownBy(() -> this.service.changePassword(null, "current", "new-secret-123"))
				.isInstanceOf(UnauthenticatedException.class);
		when(this.userService.findById(7L)).thenReturn(Optional.empty());
		assertThatThrownBy(() -> this.service.changePassword(ACTOR, "current", "new-secret-123"))
				.isInstanceOf(UserNotFoundException.class);
		this.user.setIsActive(false);
		when(this.userService.findById(7L)).thenReturn(Optional.of(this.user));
		assertThatThrownBy(() -> this.service.changePassword(ACTOR, "current", "new-secret-123"))
				.isInstanceOf(AccountDisabledException.class);
	}

	@Test
	@DisplayName("Should stage an email change and send both messages")
	void shouldRequestEmailChange() {
		when(this.userService.findById(7L)).thenReturn(Optional.of(this.user));
		when(this.passwordHasher.matches("current-secret", "stored-hash")).thenReturn(true);
		when(this.userService.existsByEmail("new@example.com")).thenReturn(false);
		when(this.actionTokenService.issue(7L, AccountActionPurpose.EMAIL_CHANGE, "new@example.com"))
				.thenReturn("change-token");

		this.service.requestEmailChange(ACTOR, "current-secret", "new@example.com");

		verify(this.userService).stageEmailChange(7L, "new@example.com");
		verify(this.emailSender).sendEmailChange("new@example.com", "change-token");
		verify(this.emailSender).sendEmailChangeNotice("john@example.com");
	}

	@Test
	@DisplayName("Should normalize the new email before staging and sending")
	void shouldNormalizeNewEmail() {
		when(this.userService.findById(7L)).thenReturn(Optional.of(this.user));
		when(this.passwordHasher.matches("current-secret", "stored-hash")).thenReturn(true);
		when(this.userService.existsByEmail("new@example.com")).thenReturn(false);
		when(this.actionTokenService.issue(7L, AccountActionPurpose.EMAIL_CHANGE, "new@example.com"))
			.thenReturn("change-token");

		this.service.requestEmailChange(ACTOR, "current-secret", " New@Example.COM ");

		verify(this.userService).stageEmailChange(7L, "new@example.com");
		verify(this.emailSender).sendEmailChange("new@example.com", "change-token");
	}

	@Test
	@DisplayName("Should reject invalid, unchanged and already registered emails")
	void shouldRejectInvalidNewEmail() {
		when(this.userService.findById(7L)).thenReturn(Optional.of(this.user));
		when(this.passwordHasher.matches("current-secret", "stored-hash")).thenReturn(true);

		assertThatThrownBy(() -> this.service.requestEmailChange(ACTOR, "current-secret", null))
				.isInstanceOf(InvalidUserDataException.class);
		assertThatThrownBy(() -> this.service.requestEmailChange(ACTOR, "current-secret", " "))
				.isInstanceOf(InvalidUserDataException.class);
		assertThatThrownBy(() -> this.service.requestEmailChange(ACTOR, "current-secret",
				"a".repeat(101) + "@example.com"))
				.isInstanceOf(InvalidUserDataException.class);
		assertThatThrownBy(() -> this.service.requestEmailChange(ACTOR, "current-secret", "not-an-email"))
				.isInstanceOf(InvalidUserDataException.class);
		assertThatThrownBy(() -> this.service.requestEmailChange(ACTOR, "current-secret", "john@example.com"))
				.isInstanceOf(InvalidUserDataException.class);

		when(this.userService.existsByEmail("taken@example.com")).thenReturn(true);
		assertThatThrownBy(() -> this.service.requestEmailChange(ACTOR, "current-secret", "taken@example.com"))
				.isInstanceOf(DuplicateUserException.class);
		verify(this.userService, never()).stageEmailChange(any(), any());
	}

	@Test
	@DisplayName("Should swallow SMTP errors and count them")
	void shouldSwallowMailFailure() {
		when(this.userService.findById(7L)).thenReturn(Optional.of(this.user));
		when(this.passwordHasher.matches("current-secret", "stored-hash")).thenReturn(true);
		when(this.userService.existsByEmail("new@example.com")).thenReturn(false);
		when(this.actionTokenService.issue(7L, AccountActionPurpose.EMAIL_CHANGE, "new@example.com"))
				.thenReturn("change-token");
		doThrow(new MailSendException("smtp down")).when(this.emailSender)
				.sendEmailChange("new@example.com", "change-token");

		this.service.requestEmailChange(ACTOR, "current-secret", "new@example.com");

		verify(this.emailDeliveryMetrics).deliveryFailed(AccountActionPurpose.EMAIL_CHANGE);
	}

	@Test
	@DisplayName("Should confirm a matching email-change token")
	void shouldConfirmEmailChange() {
		when(this.actionTokenService.consumeWithContext("change-token", AccountActionPurpose.EMAIL_CHANGE))
				.thenReturn(new AccountActionTokenService.ConsumedToken(7L, "new@example.com"));
		when(this.userService.findById(7L)).thenReturn(Optional.of(this.user));

		this.service.confirmEmailChange("change-token");

		verify(this.userService).confirmEmailChange(7L, "new@example.com");
	}

	@Test
	@DisplayName("Should defer both messages until the surrounding transaction commits")
	void shouldSendAfterCommit() {
		when(this.userService.findById(7L)).thenReturn(Optional.of(this.user));
		when(this.passwordHasher.matches("current-secret", "stored-hash")).thenReturn(true);
		when(this.userService.existsByEmail("new@example.com")).thenReturn(false);
		when(this.actionTokenService.issue(7L, AccountActionPurpose.EMAIL_CHANGE, "new@example.com"))
				.thenReturn("change-token");

		org.springframework.transaction.support.TransactionSynchronizationManager.initSynchronization();
		try {
			this.service.requestEmailChange(ACTOR, "current-secret", "new@example.com");

			verifyNoInteractions(this.emailSender);
			org.springframework.transaction.support.TransactionSynchronizationManager.getSynchronizations()
					.forEach(org.springframework.transaction.support.TransactionSynchronization::afterCommit);
			verify(this.emailSender).sendEmailChange("new@example.com", "change-token");
			verify(this.emailSender).sendEmailChangeNotice("john@example.com");
		} finally {
			org.springframework.transaction.support.TransactionSynchronizationManager.clearSynchronization();
		}
	}

	@Test
	@DisplayName("Should reject a token without context or for a missing user")
	void shouldRejectInvalidConfirmation() {
		when(this.actionTokenService.consumeWithContext("change-token", AccountActionPurpose.EMAIL_CHANGE))
				.thenReturn(new AccountActionTokenService.ConsumedToken(7L, null));
		assertThatThrownBy(() -> this.service.confirmEmailChange("change-token"))
				.isInstanceOf(InvalidAccountActionTokenException.class);

		when(this.actionTokenService.consumeWithContext("change-token", AccountActionPurpose.EMAIL_CHANGE))
				.thenReturn(new AccountActionTokenService.ConsumedToken(7L, "new@example.com"));
		when(this.userService.findById(7L)).thenReturn(Optional.empty());
		assertThatThrownBy(() -> this.service.confirmEmailChange("change-token"))
				.isInstanceOf(InvalidAccountActionTokenException.class);
		verify(this.userService, never()).confirmEmailChange(any(), any());
	}

	@Test
	@DisplayName("Should not send or stage when the current password is wrong")
	void shouldNotStageWithoutPasswordProof() {
		when(this.userService.findById(7L)).thenReturn(Optional.of(this.user));
		when(this.passwordHasher.matches("wrong", "stored-hash")).thenReturn(false);

		assertThatThrownBy(() -> this.service.requestEmailChange(ACTOR, "wrong", "new@example.com"))
				.isInstanceOf(InvalidCurrentPasswordException.class);
		verifyNoInteractions(this.emailSender);
	}
}
