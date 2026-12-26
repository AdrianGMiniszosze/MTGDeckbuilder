package com.deckbuilder.mtgdeckbuilder.model;

public enum AuthEmailMessageType {

	VERIFICATION(AccountActionPurpose.EMAIL_VERIFICATION, true),
	PASSWORD_RESET(AccountActionPurpose.PASSWORD_RESET, true),
	EMAIL_CHANGE_CONFIRMATION(AccountActionPurpose.EMAIL_CHANGE, true),
	EMAIL_CHANGE_NOTICE(AccountActionPurpose.EMAIL_CHANGE, false);

	private final AccountActionPurpose purpose;
	private final boolean tokenRequired;

	AuthEmailMessageType(AccountActionPurpose purpose, boolean tokenRequired) {
		this.purpose = purpose;
		this.tokenRequired = tokenRequired;
	}

	public AccountActionPurpose getPurpose() {
		return this.purpose;
	}

	public boolean isTokenRequired() {
		return this.tokenRequired;
	}
}
