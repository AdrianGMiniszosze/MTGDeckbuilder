package com.deckbuilder.mtgdeckbuilder.infrastructure.security;

import com.deckbuilder.mtgdeckbuilder.model.AccountActionPurpose;
import com.deckbuilder.mtgdeckbuilder.model.AuthEmailMessageType;

public record AuthEmailOutboxDelivery(long id, AuthEmailMessageType messageType, AccountActionPurpose purpose,
		String recipient, byte[] encryptedToken, int attemptCount) {

	@Override
	public String toString() {
		return "AuthEmailOutboxDelivery[id=" + id + ", messageType=" + messageType
				+ ", purpose=" + purpose + ", attemptCount=" + attemptCount + "]";
	}
}
