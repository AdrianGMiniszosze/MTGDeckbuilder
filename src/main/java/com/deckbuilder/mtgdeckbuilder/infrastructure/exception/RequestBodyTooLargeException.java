package com.deckbuilder.mtgdeckbuilder.infrastructure.exception;

import java.io.Serial;

public class RequestBodyTooLargeException extends RuntimeException {

	@Serial
	private static final long serialVersionUID = 1L;

	public RequestBodyTooLargeException(int maxBytes) {
		super("JSON request body exceeds " + maxBytes + " bytes");
	}
}
