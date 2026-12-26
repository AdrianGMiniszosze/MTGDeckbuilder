package com.deckbuilder.mtgdeckbuilder.application.implement;

import com.deckbuilder.mtgdeckbuilder.application.AuthEmailOutbox;
import com.deckbuilder.mtgdeckbuilder.application.UserService;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidAccountActionTokenException;
import com.deckbuilder.mtgdeckbuilder.model.AccountActionPurpose;
import com.deckbuilder.mtgdeckbuilder.model.AuthEmailMessageType;
import com.deckbuilder.mtgdeckbuilder.model.User;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Email verification and password recovery. Requests that could reveal whether
 * an address exists always have the same empty 202 response.
 */
@Service
@RequiredArgsConstructor
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class AccountLifecycleService {

	private final UserService userService;
	private final AccountActionTokenService actionTokenService;
	private final AuthEmailOutbox emailOutbox;
	private final RefreshTokenService refreshTokenService;

	@Transactional
	public User register(User user) {
		final User created = this.userService.createUnverified(user);
		sendVerification(created);
		return created;
	}

	@Transactional
	public void verifyEmail(String rawToken) {
		final Long userId = this.actionTokenService.consume(rawToken, AccountActionPurpose.EMAIL_VERIFICATION);
		this.userService.verifyEmail(userId);
	}

	@Transactional
	public void resendVerification(String email) {
		this.userService.findByEmail(email)
				.filter(user -> user.getEmailVerifiedAt() == null && Boolean.TRUE.equals(user.getIsActive()))
				.ifPresent(this::sendVerification);
	}

	@Transactional
	public void requestPasswordReset(String email) {
		this.userService.findByEmail(email)
				.filter(user -> Boolean.TRUE.equals(user.getIsActive()))
				.ifPresent(this::sendPasswordReset);
	}

	@Transactional
	public void resetPassword(String rawToken, String newPassword) {
		final Long userId = this.actionTokenService.consume(rawToken, AccountActionPurpose.PASSWORD_RESET);
		this.userService.resetPassword(userId, newPassword);
		this.refreshTokenService.revokeAllForUser(userId);
	}

	private void sendVerification(User user) {
		final String token = this.actionTokenService.issue(user.getId(), AccountActionPurpose.EMAIL_VERIFICATION);
		enqueueTokenEmail(user.getEmail(), token, AccountActionPurpose.EMAIL_VERIFICATION);
	}

	private void sendPasswordReset(User user) {
		final String token = this.actionTokenService.issue(user.getId(), AccountActionPurpose.PASSWORD_RESET);
		enqueueTokenEmail(user.getEmail(), token, AccountActionPurpose.PASSWORD_RESET);
	}

	private void enqueueTokenEmail(String email, String token, AccountActionPurpose purpose) {
		final AuthEmailMessageType type = purpose == AccountActionPurpose.EMAIL_VERIFICATION
				? AuthEmailMessageType.VERIFICATION
				: AuthEmailMessageType.PASSWORD_RESET;
		this.emailOutbox.enqueue(type, email, token);
	}
}
