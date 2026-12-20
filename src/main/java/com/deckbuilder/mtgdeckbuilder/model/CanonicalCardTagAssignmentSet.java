package com.deckbuilder.mtgdeckbuilder.model;

import java.util.List;
import java.util.UUID;

public record CanonicalCardTagAssignmentSet(Long cardId, UUID oracleId, List<CanonicalCardTagAssignment> assignments) {
}
