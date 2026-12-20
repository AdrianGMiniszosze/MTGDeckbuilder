package com.deckbuilder.mtgdeckbuilder.model;

import java.util.UUID;

public record TaggerEvidence(UUID oracleId, String weight, String annotation) {
}
