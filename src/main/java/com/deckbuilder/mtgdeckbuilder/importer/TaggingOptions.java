package com.deckbuilder.mtgdeckbuilder.importer;

import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingRunRequest;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.UUID;

@Component
@Profile("tagging")
@ConfigurationProperties(prefix = "tagging")
public class TaggingOptions {
	private String mode = "pilot";
	private boolean dryRun = true;
	private Integer limit = 25;
	private UUID retryFailedRunId;
	private UUID resumeRunId;

	public String getMode() {
		return mode;
	}

	public void setMode(String mode) {
		this.mode = mode;
	}

	public boolean isDryRun() {
		return dryRun;
	}

	public void setDryRun(boolean dryRun) {
		this.dryRun = dryRun;
	}

	public Integer getLimit() {
		return limit;
	}

	public void setLimit(Integer limit) {
		this.limit = limit;
	}

	public UUID getRetryFailedRunId() {
		return retryFailedRunId;
	}

	public void setRetryFailedRunId(UUID retryFailedRunId) {
		this.retryFailedRunId = retryFailedRunId;
	}

	public UUID getResumeRunId() {
		return resumeRunId;
	}

	public void setResumeRunId(UUID resumeRunId) {
		this.resumeRunId = resumeRunId;
	}

	public void validate() {
		if (this.retryFailedRunId != null && this.resumeRunId != null) {
			throw new IllegalArgumentException("retryFailedRunId and resumeRunId are mutually exclusive");
		}
		if (this.mode == null || !Set.of("pilot", "full", "incremental").contains(this.mode)
				|| (this.limit != null && (this.limit < 1 || this.limit > 1_000))
				|| ("pilot".equals(this.mode) && this.limit == null)) {
			throw new IllegalArgumentException("Invalid tagging options");
		}
	}

	public TaggingRunRequest toRequest() {
		validate();
		return new TaggingRunRequest(this.mode, this.dryRun, this.limit, this.retryFailedRunId, this.resumeRunId);
	}
}
