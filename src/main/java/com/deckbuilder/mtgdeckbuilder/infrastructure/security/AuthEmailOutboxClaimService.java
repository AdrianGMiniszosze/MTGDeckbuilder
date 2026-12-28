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
import java.util.ArrayList;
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
			scrub(expired);
		}
		final List<AuthEmailOutboxDelivery> deliveries = new ArrayList<>();
		for (final AuthEmailOutboxEntity entity : this.repository.lockDueBatch(now,
				this.properties.getBatchSize())) {
			if (entity.getStatus() == AuthEmailOutboxStatus.PROCESSING) {
				// A crashed worker left this lease to expire: count that attempt so
				// endless crashes eventually bury the message instead of looping.
				final int attempts = entity.getAttemptCount() + 1;
				entity.setAttemptCount(attempts);
				if (attempts >= this.properties.getMaxAttempts()) {
					scrub(entity);
					continue;
				}
			}
			entity.setStatus(AuthEmailOutboxStatus.PROCESSING);
			entity.setLockedUntil(now.plus(this.properties.getLeaseDuration()));
			deliveries.add(new AuthEmailOutboxDelivery(entity.getId(), entity.getMessageType(),
					entity.getPurpose(), entity.getRecipient(), entity.getEncryptedToken(),
					entity.getAttemptCount()));
		}
		return deliveries;
	}

	private static void scrub(AuthEmailOutboxEntity entity) {
		entity.setStatus(AuthEmailOutboxStatus.DEAD);
		entity.setRecipient(null);
		entity.setEncryptedToken(null);
		entity.setTokenExpiresAt(null);
		entity.setLockedUntil(null);
	}
}
