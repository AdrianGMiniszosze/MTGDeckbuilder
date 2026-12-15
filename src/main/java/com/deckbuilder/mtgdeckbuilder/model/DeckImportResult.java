package com.deckbuilder.mtgdeckbuilder.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DeckImportResult {
	private boolean dryRun;
	private DeckImportSummary summary;
	private List<DeckImportIssue> issues;
	private Deck deck;
	private DeckValidationResult validation;
}
