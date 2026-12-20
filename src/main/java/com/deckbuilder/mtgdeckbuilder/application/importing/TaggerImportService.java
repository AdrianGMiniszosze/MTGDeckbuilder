package com.deckbuilder.mtgdeckbuilder.application.importing;

import com.deckbuilder.mtgdeckbuilder.importer.ImportOptions;
import com.deckbuilder.mtgdeckbuilder.infrastructure.importer.ImportLock;
import com.deckbuilder.mtgdeckbuilder.infrastructure.importer.ScryfallTaggerBulkReader;
import com.deckbuilder.mtgdeckbuilder.infrastructure.importer.TaggerImportDao;
import com.deckbuilder.mtgdeckbuilder.model.ScryfallTaggerEvidence;
import com.deckbuilder.mtgdeckbuilder.model.ScryfallTaggerTag;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Imports a complete local Tagger snapshot without making partial evidence visible.
 */
@Service
@Profile("import")
public class TaggerImportService {

	private final TaggerImportDao dao;
	private final ScryfallTaggerBulkReader reader;
	private final DataSource dataSource;
	private final TransactionTemplate transactionTemplate;

	public TaggerImportService(
			TaggerImportDao dao,
			ScryfallTaggerBulkReader reader,
			DataSource dataSource,
			PlatformTransactionManager transactionManager) {
		this.dao = dao;
		this.reader = reader;
		this.dataSource = dataSource;
		this.transactionTemplate = new TransactionTemplate(transactionManager);
	}

	public TaggerImportSummary importFile(
			java.nio.file.Path file,
			int batchSize,
			long maxBytes,
			int maxErrors) throws IOException, SQLException {
		validate(file, batchSize, maxBytes, maxErrors);
		try (StagedFile staged = stageFile(file, maxBytes)) {
			final Optional<ImportLock> lock = ImportLock.tryAcquire(this.dataSource);
			if (lock.isEmpty()) {
				throw new IllegalStateException("Another import is already running");
			}
			try (ImportLock ignored = lock.get()) {
				this.dao.failAbandonedRuns();
				final Optional<Long> completedVersion = this.dao.findCompletedVersion(staged.sha256());
				if (completedVersion.isPresent()) {
					return new TaggerImportSummary(staged.sha256(), completedVersion.get(),
							0, 0, 0, 0, 0, true, List.of());
				}
				return importLocked(staged.path(), file.getFileName().toString(), staged.sha256(),
						batchSize, maxErrors);
			}
		}
	}

	private TaggerImportSummary importLocked(
			java.nio.file.Path file,
			String sourceName,
			String sha256,
			int batchSize,
			int maxErrors) throws IOException {
		final UUID runId = UUID.randomUUID();
		final long version = this.dao.beginRun(runId, sha256, sourceName);
		final ImportCounts counts = new ImportCounts();
		final List<ScryfallTaggerTag> batch = new ArrayList<>(batchSize);
		try {
			final ScryfallTaggerBulkReader.ReadResult result = this.reader.read(file, maxErrors, tag -> {
				batch.add(tag);
				if (batch.size() >= batchSize) {
					writeBatch(runId, batch, counts);
					batch.clear();
				}
			});
			if (!batch.isEmpty()) {
				writeBatch(runId, batch, counts);
			}
			int errors = result.errors();
			final List<String> messages = new ArrayList<>(result.errorMessages());
			if (result.tagsRead() == 0) {
				errors++;
				if (messages.size() < maxErrors) {
					messages.add("Tagger bulk contains no valid tags");
				}
			}
			if (errors > 0) {
				this.dao.failRun(runId, result.tagsRead(), result.evidenceRead(),
						counts.unknownOracleCount, errors);
				return new TaggerImportSummary(sha256, version, result.tagsRead(), result.evidenceRead(),
						result.duplicateEvidence(), counts.unknownOracleCount, errors, false, messages);
			}
			this.dao.completeRun(runId, result.tagsRead(), result.evidenceRead(), counts.unknownOracleCount);
			return new TaggerImportSummary(sha256, version, result.tagsRead(), result.evidenceRead(),
					result.duplicateEvidence(), counts.unknownOracleCount, 0, false, List.of());
		}
		catch (IOException | RuntimeException ex) {
			try {
				this.dao.failRun(runId, counts.tagsWritten, counts.evidenceWritten,
						counts.unknownOracleCount, 1);
			}
			catch (RuntimeException cleanupFailure) {
				ex.addSuppressed(cleanupFailure);
			}
			throw ex;
		}
	}

	private void writeBatch(UUID runId, List<ScryfallTaggerTag> batch, ImportCounts counts) {
		final List<UUID> oracleIds = batch.stream()
				.flatMap(tag -> tag.taggings().stream())
				.map(ScryfallTaggerEvidence::oracleId)
				.toList();
		this.transactionTemplate.executeWithoutResult(status -> {
			counts.unknownOracleCount += this.dao.countUnknownOracleEvidence(oracleIds);
			this.dao.insertBatch(runId, batch);
		});
		counts.tagsWritten += batch.size();
		counts.evidenceWritten += oracleIds.size();
	}

	private static void validate(java.nio.file.Path file, int batchSize, long maxBytes, int maxErrors) {
		if (file == null || !java.nio.file.Files.isRegularFile(file) || !java.nio.file.Files.isReadable(file)) {
			throw new IllegalArgumentException("--import.oracle-tags is not a readable file");
		}
		if (batchSize < 1 || batchSize > ImportOptions.MAX_BATCH_SIZE) {
			throw new IllegalArgumentException("--import.batch-size must be between 1 and "
					+ ImportOptions.MAX_BATCH_SIZE);
		}
		if (maxBytes < 1) {
			throw new IllegalArgumentException("--import.oracle-tags-max-bytes must be positive");
		}
		if (maxErrors < 0) {
			throw new IllegalArgumentException("--import.oracle-tags-max-errors must not be negative");
		}
	}

	private static StagedFile stageFile(java.nio.file.Path source, long maxBytes) throws IOException {
		final java.nio.file.Path staged = java.nio.file.Files.createTempFile("scryfall-oracle-tags-", ".json");
		try {
			final MessageDigest digest = MessageDigest.getInstance("SHA-256");
			try (InputStream input = java.nio.file.Files.newInputStream(source);
					OutputStream output = java.nio.file.Files.newOutputStream(staged)) {
				final byte[] buffer = new byte[8192];
				long bytesCopied = 0;
				int count;
				while ((count = input.read(buffer)) != -1) {
					if (bytesCopied > maxBytes - count) {
						throw new IllegalArgumentException(
								"--import.oracle-tags exceeds the configured byte limit");
					}
					bytesCopied += count;
					digest.update(buffer, 0, count);
					output.write(buffer, 0, count);
				}
			}
			return new StagedFile(staged, HexFormat.of().formatHex(digest.digest()));
		}
		catch (NoSuchAlgorithmException ex) {
			final IllegalStateException failure = new IllegalStateException("SHA-256 is unavailable", ex);
			deleteAfterFailure(staged, failure);
			throw failure;
		}
		catch (IOException | RuntimeException ex) {
			deleteAfterFailure(staged, ex);
			throw ex;
		}
	}

	private static void deleteAfterFailure(java.nio.file.Path staged, Exception failure) {
		try {
			java.nio.file.Files.deleteIfExists(staged);
		}
		catch (IOException cleanupFailure) {
			failure.addSuppressed(cleanupFailure);
		}
	}

	private static final class ImportCounts {
		private int tagsWritten;
		private int evidenceWritten;
		private int unknownOracleCount;
	}

	private record StagedFile(java.nio.file.Path path, String sha256) implements AutoCloseable {
		@Override
		public void close() throws IOException {
			java.nio.file.Files.deleteIfExists(this.path);
		}
	}
}
