package com.deckbuilder.mtgdeckbuilder.infrastructure.security;

import com.deckbuilder.mtgdeckbuilder.application.AuthEmailSender;
import com.deckbuilder.mtgdeckbuilder.model.AuthEmailMessageType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class AuthEmailOutboxWorker {

	private final AuthEmailOutboxClaimService claimService;
	private final AuthEmailOutboxStateService stateService;
	private final AuthEmailOutboxTokenCipher tokenCipher;
	private final AuthEmailSender emailSender;
	private final AuthEmailDeliveryMetrics metrics;

	public void processDueMessages() {
		final List<AuthEmailOutboxDelivery> deliveries = this.claimService.claimDue();
		for (int index = 0; index < deliveries.size(); index++) {
			final AuthEmailOutboxDelivery delivery = deliveries.get(index);
			final List<Long> remainingIds = new ArrayList<>(deliveries.size() - index);
			for (int remaining = index; remaining < deliveries.size(); remaining++) {
				remainingIds.add(deliveries.get(remaining).id());
			}
			this.stateService.renewLeases(remainingIds);
			try {
				send(delivery);
				this.stateService.delivered(delivery.id());
			} catch (RuntimeException exception) {
				this.metrics.deliveryFailed(delivery.purpose());
				log.warn("Authentication email delivery failed; purpose={}", delivery.purpose());
				try {
					this.stateService.failed(delivery.id(), delivery.attemptCounted());
				} catch (RuntimeException persistenceException) {
					log.warn("Authentication email failure state update skipped; purpose={}", delivery.purpose());
				}
			}
		}
	}

	private void send(AuthEmailOutboxDelivery delivery) {
		final String token = delivery.encryptedToken() == null ? null
				: this.tokenCipher.decrypt(delivery.encryptedToken());
		if (delivery.messageType() == AuthEmailMessageType.VERIFICATION) {
			this.emailSender.sendVerification(delivery.recipient(), token);
		} else if (delivery.messageType() == AuthEmailMessageType.PASSWORD_RESET) {
			this.emailSender.sendPasswordReset(delivery.recipient(), token);
		} else if (delivery.messageType() == AuthEmailMessageType.EMAIL_CHANGE_CONFIRMATION) {
			this.emailSender.sendEmailChange(delivery.recipient(), token);
		} else {
			this.emailSender.sendEmailChangeNotice(delivery.recipient());
		}
	}
}
