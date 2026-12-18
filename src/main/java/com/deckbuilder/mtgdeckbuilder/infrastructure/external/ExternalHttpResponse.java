package com.deckbuilder.mtgdeckbuilder.infrastructure.external;

public record ExternalHttpResponse(int statusCode, String location, byte[] body) {
}
