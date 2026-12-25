package com.deckbuilder.mtgdeckbuilder.application.tagging;

import java.util.UUID;

public record TaggingIdentity(UUID oracleId, Long fallbackCardId) {
}
