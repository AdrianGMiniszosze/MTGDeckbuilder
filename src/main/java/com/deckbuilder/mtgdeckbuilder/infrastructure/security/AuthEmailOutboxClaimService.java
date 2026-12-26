package com.deckbuilder.mtgdeckbuilder.infrastructure.security;

import com.deckbuilder.mtgdeckbuilder.infrastructure.AuthEmailOutboxRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.AuthEmailOutboxEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.AuthEmailOutboxStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class AuthEmailOutboxClaimService {

	private final AuthEmailOutboxRepository repository;
	private final AuthEmailOutboxProperties properties;
	private final Clock clock;

	@Transactional
	public List<AuthEmailOutboxDelivery> claimDue() {
		final LocalDateTime now = LocalDateTime.now(this.clock);
		for (final AuthEmailOutboxEntity expired : this.repository
				.lockExpiredTokenMessages(now, this.properties.getBatchSize())) {
			expired.setStatus(AuthEmailOutboxStatus.DEAD);
			expired.setRecipient(null);
			expired.setEncryptedToken(null);
			expired.setTokenExpiresAt(null);
			expired.setLockedUntil(null);
		}
		return this.repository.lockDueBatch(now, this.properties.getBatchSize()).stream().map(entity -> {
			entity.setStatus(AuthEmailOutboxStatus.PROCESSING);
			entity.setLockedUntil(now.plus(this.properties.getLeaseDuration()));
			return new AuthEmailOutboxDelivery(entity.getId(), entity.getMessageType(), entity.getPurpose(),
					entity.getRecipient(), entity.getEncryptedToken(), entity.getAttemptCount());
		}).toList();
	}
}
