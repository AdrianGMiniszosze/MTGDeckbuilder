package com.deckbuilder.mtgdeckbuilder.infrastructure.security;

import com.deckbuilder.mtgdeckbuilder.application.AuthEmailOutbox;
import com.deckbuilder.mtgdeckbuilder.infrastructure.AuthEmailOutboxRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.AuthEmailOutboxEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.AuthEmailOutboxStatus;
import com.deckbuilder.mtgdeckbuilder.model.AccountActionPurpose;
import com.deckbuilder.mtgdeckbuilder.model.AuthEmailMessageType;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.Duration;

@Service
@RequiredArgsConstructor
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class AuthEmailOutboxService implements AuthEmailOutbox {

	private final AuthEmailOutboxRepository repository;
	private final AuthEmailOutboxTokenCipher tokenCipher;
	private final AuthEmailProperties emailProperties;
	private final Clock clock;

	@Override
	@Transactional
	public void enqueue(AuthEmailMessageType messageType, String recipient, String rawToken) {
		if (messageType == null || recipient == null || recipient.isBlank()
				|| messageType.isTokenRequired() != (rawToken != null && !rawToken.isBlank())) {
			throw new IllegalArgumentException("Invalid authentication email message");
		}
		final LocalDateTime now = LocalDateTime.now(this.clock);
		final AuthEmailOutboxEntity entity = new AuthEmailOutboxEntity();
		entity.setMessageType(messageType);
		entity.setPurpose(messageType.getPurpose());
		entity.setRecipient(recipient);
		entity.setStatus(AuthEmailOutboxStatus.PENDING);
		entity.setAttemptCount(0);
		entity.setNextAttemptAt(now);
		entity.setCreatedAt(now);
		if (messageType.isTokenRequired()) {
			entity.setEncryptedToken(this.tokenCipher.encrypt(rawToken));
			entity.setTokenExpiresAt(now.plus(tokenLifetime(messageType.getPurpose())));
		}
		this.repository.save(entity);
	}

	private Duration tokenLifetime(AccountActionPurpose purpose) {
		return switch (purpose) {
			case EMAIL_VERIFICATION -> this.emailProperties.getVerificationTokenTtl();
			case PASSWORD_RESET -> this.emailProperties.getPasswordResetTokenTtl();
			case EMAIL_CHANGE -> this.emailProperties.getEmailChangeTokenTtl();
		};
	}
}
