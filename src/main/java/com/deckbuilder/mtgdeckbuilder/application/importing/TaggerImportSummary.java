package com.deckbuilder.mtgdeckbuilder.application.importing;

import java.util.List;

public record TaggerImportSummary(
		String sha256,
		Long version,
		int tagsRead,
		int evidenceRead,
		int duplicateEvidence,
		int unknownOracleCount,
		int errors,
		boolean skipped,
		List<String> errorMessages) {

	public TaggerImportSummary {
		errorMessages = List.copyOf(errorMessages);
	}

	public boolean hasFailures() {
		return errors > 0;
	}

	@Override
	public String toString() {
		return ("Tagger sha256=%s version=%s tags=%d evidence=%d duplicateEvidence=%d "
				+ "unknownOracleEvidence=%d errors=%d skipped=%s")
				.formatted(sha256, version, tagsRead, evidenceRead, duplicateEvidence,
						unknownOracleCount, errors, skipped);
	}
}
