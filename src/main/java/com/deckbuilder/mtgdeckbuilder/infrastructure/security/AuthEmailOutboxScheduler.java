package com.deckbuilder.mtgdeckbuilder.infrastructure.security;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnProperty(prefix = "app.security.email.outbox", name = "worker-enabled",
		havingValue = "true", matchIfMissing = true)
public class AuthEmailOutboxScheduler {

	private final AuthEmailOutboxWorker worker;
	private final AuthEmailOutboxStateService stateService;

	@Scheduled(fixedDelayString = "${app.security.email.outbox.poll-delay:PT5S}")
	public void poll() {
		this.worker.processDueMessages();
	}

	@Scheduled(fixedDelayString = "${app.security.email.outbox.purge-delay:PT1H}")
	public void purge() {
		this.stateService.purgeDead();
	}
}
