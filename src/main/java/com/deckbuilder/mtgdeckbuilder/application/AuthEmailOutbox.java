package com.deckbuilder.mtgdeckbuilder.application;

import com.deckbuilder.mtgdeckbuilder.model.AuthEmailMessageType;

public interface AuthEmailOutbox {

	void enqueue(AuthEmailMessageType messageType, String recipient, String rawToken);
}
