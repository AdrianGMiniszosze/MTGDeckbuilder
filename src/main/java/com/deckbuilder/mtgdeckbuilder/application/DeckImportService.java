package com.deckbuilder.mtgdeckbuilder.application;

import com.deckbuilder.mtgdeckbuilder.model.DeckImportMode;
import com.deckbuilder.mtgdeckbuilder.model.DeckImportResult;

/**
 * Imports Arena/Moxfield-style lists into an existing deck.
 *
 * <p>
 * {@code dryRun} runs the same parser and resolution as a real import but never
 * writes. A replace import is atomic: unresolved card lines abort it before any
 * row is touched.
 */
public interface DeckImportService {

	DeckImportResult importDeck(Long deckId, DeckImportMode mode, String text, boolean dryRun);

	DeckImportResult importDeck(Long deckId, DeckImportMode mode, String text, boolean dryRun, Long expectedVersion);
}
