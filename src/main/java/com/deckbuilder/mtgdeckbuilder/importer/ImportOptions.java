package com.deckbuilder.mtgdeckbuilder.importer;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Command-line options for the {@code import} profile.
 *
 * <p>
 * Defaults follow D-025 and D-031: batches of 500 and no partial limit. The
 * limit exists for development fixtures and never marks cards as obsolete,
 * because a partial load has not seen the whole catalogue.
 */
@Component
@Profile("import")
@ConfigurationProperties(prefix = "import")
public class ImportOptions {

	public static final int DEFAULT_BATCH_SIZE = 500;
	public static final int MAX_BATCH_SIZE = 5000;
	public static final long DEFAULT_ORACLE_TAGS_MAX_BYTES = 536_870_912L;
	public static final int DEFAULT_ORACLE_TAGS_MAX_ERRORS = 100;

	private Path file;
	private Path rulings;
	private Path oracleTags;
	private int batchSize = DEFAULT_BATCH_SIZE;
	private Integer limit;
	private long oracleTagsMaxBytes = DEFAULT_ORACLE_TAGS_MAX_BYTES;
	private int oracleTagsMaxErrors = DEFAULT_ORACLE_TAGS_MAX_ERRORS;

	public Path getFile() {
		return file;
	}

	public void setFile(Path file) {
		this.file = file;
	}

	public Path getRulings() {
		return rulings;
	}

	public void setRulings(Path rulings) {
		this.rulings = rulings;
	}

	public Path getOracleTags() {
		return oracleTags;
	}

	public void setOracleTags(Path oracleTags) {
		this.oracleTags = oracleTags;
	}

	public int getBatchSize() {
		return batchSize;
	}

	public void setBatchSize(int batchSize) {
		this.batchSize = batchSize;
	}

	public Integer getLimit() {
		return limit;
	}

	public void setLimit(Integer limit) {
		this.limit = limit;
	}

	public long getOracleTagsMaxBytes() {
		return oracleTagsMaxBytes;
	}

	public void setOracleTagsMaxBytes(long oracleTagsMaxBytes) {
		this.oracleTagsMaxBytes = oracleTagsMaxBytes;
	}

	public int getOracleTagsMaxErrors() {
		return oracleTagsMaxErrors;
	}

	public void setOracleTagsMaxErrors(int oracleTagsMaxErrors) {
		this.oracleTagsMaxErrors = oracleTagsMaxErrors;
	}

	/**
	 * Fails with the same exit code 2 path as missing configuration.
	 */
	public void validate() {
		if (file == null && oracleTags == null) {
			throw new IllegalArgumentException("at least one import file is required");
		}
		if (file != null && !Files.isRegularFile(file)) {
			throw new IllegalArgumentException("--import.file is not a readable file: " + file);
		}
		if (rulings != null && file == null) {
			throw new IllegalArgumentException("--import.rulings requires --import.file");
		}
		if (rulings != null && !Files.isRegularFile(rulings)) {
			throw new IllegalArgumentException("--import.rulings is not a readable file: " + rulings);
		}
		if (oracleTags != null && !Files.isRegularFile(oracleTags)) {
			throw new IllegalArgumentException("--import.oracle-tags is not a readable file: " + oracleTags);
		}
		if (batchSize < 1 || batchSize > MAX_BATCH_SIZE) {
			throw new IllegalArgumentException(
					"--import.batch-size must be between 1 and " + MAX_BATCH_SIZE);
		}
		if (limit != null && (limit < 1 || file == null)) {
			throw new IllegalArgumentException("--import.limit must be a positive number");
		}
		validateOracleTagsLimits();
	}

	public void validateCards() {
		if (file == null) {
			throw new IllegalArgumentException("--import.file is required");
		}
		validate();
	}

	public void validateOracleTags() {
		if (oracleTags == null) {
			throw new IllegalArgumentException("--import.oracle-tags is required");
		}
		validate();
	}

	private void validateOracleTagsLimits() {
		if (oracleTagsMaxBytes < 1) {
			throw new IllegalArgumentException("--import.oracle-tags-max-bytes must be positive");
		}
		if (oracleTagsMaxErrors < 0) {
			throw new IllegalArgumentException("--import.oracle-tags-max-errors must not be negative");
		}
	}
}
