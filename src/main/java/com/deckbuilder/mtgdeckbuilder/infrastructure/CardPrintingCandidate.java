package com.deckbuilder.mtgdeckbuilder.infrastructure;

import java.time.LocalDate;

/**
 * Lightweight printing row used by deck import resolution. Only the fields
 * needed to pick a printing are selected, so the import never hydrates full
 * card entities (and their element collections).
 */
public record CardPrintingCandidate(Long id, String name, String collectorNumber, String setCode,
		LocalDate releasedAt) {
}
