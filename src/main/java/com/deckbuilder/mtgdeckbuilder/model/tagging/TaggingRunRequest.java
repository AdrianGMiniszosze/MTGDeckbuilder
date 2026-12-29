package com.deckbuilder.mtgdeckbuilder.model.tagging;

import java.util.Set;
import java.util.UUID;

public record TaggingRunRequest(String mode, boolean dryRun, Integer limit, UUID retryFailedRunId,
		UUID resumeRunId) {
	public TaggingRunRequest(String mode, boolean dryRun, Integer limit, UUID retryFailedRunId) {
		this(mode, dryRun, limit, retryFailedRunId, null);
	}

	public TaggingRunRequest {
		if (retryFailedRunId != null && resumeRunId != null) {
			throw new IllegalArgumentException(
					"Invalid tagging run options: retryFailedRunId and resumeRunId are mutually exclusive");
		}
		if (mode == null || !Set.of("pilot", "full", "incremental").contains(mode)
				|| (limit != null && (limit < 1 || limit > 1_000))
				|| ("pilot".equals(mode) && limit == null)) {
			throw new IllegalArgumentException("Invalid tagging run options");
		}
	}
}
