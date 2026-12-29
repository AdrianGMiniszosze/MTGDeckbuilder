package com.deckbuilder.mtgdeckbuilder.infrastructure.security;

import com.deckbuilder.mtgdeckbuilder.infrastructure.AuthEmailOutboxRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.AuthEmailOutboxEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.AuthEmailOutboxStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class AuthEmailOutboxStateService {

	private final AuthEmailOutboxRepository repository;
	private final AuthEmailOutboxProperties properties;
	private final Clock clock;

	@Transactional
	public void delivered(long id) {
		this.repository.deleteById(id);
	}

	@Transactional
	public void renewLeases(List<Long> ids) {
		final LocalDateTime now = LocalDateTime.now(this.clock);
		this.repository.renewLeases(ids, AuthEmailOutboxStatus.PROCESSING,
				now.plus(this.properties.getLeaseDuration()));
	}

	@Transactional
	public int purgeDead() {
		final LocalDateTime cutoff = LocalDateTime.now(this.clock).minus(this.properties.getDeadRetention());
		return this.repository.deleteByStatusAndCreatedAtBefore(AuthEmailOutboxStatus.DEAD, cutoff);
	}

	@Transactional
	public void failed(long id) {
		failed(id, false);
	}

	@Transactional
	public void failed(long id, boolean attemptAlreadyCounted) {
		final AuthEmailOutboxEntity entity = this.repository.findById(id)
				.orElseThrow(() -> new IllegalStateException("Claimed authentication email is missing"));
		final int failures = attemptAlreadyCounted ? entity.getAttemptCount() : entity.getAttemptCount() + 1;
		entity.setAttemptCount(failures);
		entity.setLockedUntil(null);
		if (failures >= this.properties.getMaxAttempts()) {
			entity.setStatus(AuthEmailOutboxStatus.DEAD);
			entity.setRecipient(null);
			entity.setEncryptedToken(null);
			entity.setTokenExpiresAt(null);
			return;
		}
		entity.setStatus(AuthEmailOutboxStatus.PENDING);
		entity.setNextAttemptAt(LocalDateTime.now(this.clock).plus(retryDelay(failures)));
	}

	private Duration retryDelay(int failures) {
		Duration delay = this.properties.getInitialRetryDelay();
		for (int attempt = 1; attempt < failures; attempt++) {
			if (delay.compareTo(this.properties.getMaximumRetryDelay().dividedBy(2)) >= 0) {
				return this.properties.getMaximumRetryDelay();
			}
			delay = delay.multipliedBy(2);
		}
		return delay;
	}
}
