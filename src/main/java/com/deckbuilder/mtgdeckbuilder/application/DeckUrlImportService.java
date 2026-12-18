package com.deckbuilder.mtgdeckbuilder.application;

import com.deckbuilder.mtgdeckbuilder.model.DeckImportMode;
import com.deckbuilder.mtgdeckbuilder.model.DeckImportResult;

/**
 * Imports a supported public external deck URL through the existing text
 * import pipeline. Network access is restricted by the configured allowlist.
 */
public interface DeckUrlImportService {

	DeckImportResult importFromUrl(Long deckId, String url, DeckImportMode mode, boolean dryRun,
			Long expectedVersion);
}
