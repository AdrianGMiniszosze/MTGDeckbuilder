package com.deckbuilder.mtgdeckbuilder.infrastructure.security;

import com.deckbuilder.mtgdeckbuilder.model.AccountActionPurpose;
import com.deckbuilder.mtgdeckbuilder.model.AuthEmailMessageType;

public record AuthEmailOutboxDelivery(long id, AuthEmailMessageType messageType, AccountActionPurpose purpose,
		String recipient, byte[] encryptedToken, int attemptCount, boolean attemptCounted) {

	public AuthEmailOutboxDelivery(long id, AuthEmailMessageType messageType, AccountActionPurpose purpose,
			String recipient, byte[] encryptedToken, int attemptCount) {
		this(id, messageType, purpose, recipient, encryptedToken, attemptCount, false);
	}

	@Override
	public String toString() {
		return "AuthEmailOutboxDelivery[id=" + id + ", messageType=" + messageType
				+ ", purpose=" + purpose + ", attemptCount=" + attemptCount + "]";
	}
}
