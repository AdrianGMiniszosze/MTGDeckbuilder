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
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.mail.MailException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.regex.Pattern;

/**
 * Self-service credential changes. Both password and email changes require the
 * current password; email changes are a double opt-in that keeps the verified
 * address until the new one is confirmed.
 */
@Service
@RequiredArgsConstructor
@Slf4j
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class AccountSecurityService {

	private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
	private static final int MAX_EMAIL_LENGTH = 100;

	private final UserService userService;
	private final PasswordHasher passwordHasher;
	private final AccountActionTokenService actionTokenService;
	private final AuthEmailSender emailSender;
	private final AuthEmailDeliveryMetrics emailDeliveryMetrics;

	@Transactional
	public void changePassword(Actor actor, String currentPassword, String newPassword) {
		final User user = requireActiveUser(actor);
		requireCurrentPassword(user, currentPassword);
		this.userService.changePassword(user.getId(), newPassword);
	}

	@Transactional
	public void requestEmailChange(Actor actor, String currentPassword, String newEmail) {
		final User user = requireActiveUser(actor);
		requireCurrentPassword(user, currentPassword);
		final String email = normalizeEmail(newEmail);
		validateNewEmail(user, email);
		if (this.userService.existsByEmail(email)) {
			throw new DuplicateUserException("email", email);
		}

		this.userService.stageEmailChange(user.getId(), email);
		final String token = this.actionTokenService.issue(user.getId(), AccountActionPurpose.EMAIL_CHANGE,
				email);
		final String previousEmail = user.getEmail();
		afterCommit(() -> {
			sendSafely(() -> this.emailSender.sendEmailChange(email, token));
			sendSafely(() -> this.emailSender.sendEmailChangeNotice(previousEmail));
		});
	}

	@Transactional
	public void confirmEmailChange(String rawToken) {
		final AccountActionTokenService.ConsumedToken token = this.actionTokenService
				.consumeWithContext(rawToken, AccountActionPurpose.EMAIL_CHANGE);
		if (token.context() == null) {
			throw new InvalidAccountActionTokenException();
		}
		if (this.userService.findById(token.userId()).isEmpty()) {
			throw new InvalidAccountActionTokenException();
		}
		this.userService.confirmEmailChange(token.userId(), token.context());
	}

	private User requireActiveUser(Actor actor) {
		if (actor == null) {
			throw new UnauthenticatedException();
		}
		final User user = this.userService.findById(actor.userId())
				.orElseThrow(() -> new UserNotFoundException(actor.userId()));
		if (!Boolean.TRUE.equals(user.getIsActive())) {
			throw new AccountDisabledException();
		}
		return user;
	}

	private void requireCurrentPassword(User user, String currentPassword) {
		if (currentPassword == null || currentPassword.isBlank()
				|| !this.passwordHasher.matches(currentPassword, user.getHashedPassword())) {
			throw new InvalidCurrentPasswordException();
		}
	}

	private static void validateNewEmail(User user, String newEmail) {
		if (newEmail == null || newEmail.isBlank() || newEmail.length() > MAX_EMAIL_LENGTH
				|| !EMAIL.matcher(newEmail).matches()) {
			throw new InvalidUserDataException("new_email is invalid");
		}
		if (newEmail.equals(user.getEmail())) {
			throw new InvalidUserDataException("new_email must differ from the current email");
		}
	}

	private static String normalizeEmail(String email) {
		return email == null ? null : email.trim().toLowerCase(java.util.Locale.ROOT);
	}

	private void sendSafely(Runnable delivery) {
		try {
			delivery.run();
		} catch (MailException exception) {
			// Do not log addresses or bearer-like action tokens. The pending
			// change stays stored and the user can request it again.
			log.warn("Email-change delivery failed");
			this.emailDeliveryMetrics.deliveryFailed(AccountActionPurpose.EMAIL_CHANGE);
		}
	}

	private static void afterCommit(Runnable action) {
		if (TransactionSynchronizationManager.isSynchronizationActive()) {
			TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
				@Override
				public void afterCommit() {
					action.run();
				}
			});
		} else {
			action.run();
		}
	}
}
