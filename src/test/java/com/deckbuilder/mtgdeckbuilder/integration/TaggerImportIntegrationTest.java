package com.deckbuilder.mtgdeckbuilder.integration;

import com.deckbuilder.mtgdeckbuilder.application.importing.TaggerImportService;
import com.deckbuilder.mtgdeckbuilder.infrastructure.importer.ScryfallTaggerBulkReader;
import com.deckbuilder.mtgdeckbuilder.infrastructure.importer.TaggerImportDao;
import com.deckbuilder.mtgdeckbuilder.model.ScryfallTaggerTag;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;

import javax.sql.DataSource;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.util.HexFormat;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Tagger import (PostgreSQL)")
class TaggerImportIntegrationTest {

	private static final UUID TAG_ID = UUID.fromString("6b5b90c1-bc13-41be-a2e4-0dd80e278a00");
	private static final UUID NEXT_TAG_ID = UUID.fromString("7b5b90c1-bc13-41be-a2e4-0dd80e278a00");
	private static final UUID KNOWN_ORACLE_ID = UUID.fromString("1b5b90c1-bc13-41be-a2e4-0dd80e278a00");
	private static final UUID UNKNOWN_ORACLE_ID = UUID.fromString("2b5b90c1-bc13-41be-a2e4-0dd80e278a00");

	@TempDir
	Path tempDir;

	private static PostgreSQLContainer<?> postgres;
	private static DataSource dataSource;
	private static JdbcTemplate jdbc;
	private TaggerImportService service;
	private TaggerImportDao dao;

	@BeforeAll
	static void startDatabase() {
		postgres = new PostgreSQLContainer<>("pgvector/pgvector:pg16")
				.withDatabaseName("mtg_tagger_test")
				.withUsername("test")
				.withPassword("test");
		postgres.start();
		Flyway.configure()
				.dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
				.locations("classpath:db/migration")
				.load()
				.migrate();
		dataSource = new DriverManagerDataSource(
				postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
		jdbc = new JdbcTemplate(dataSource);
	}

	@BeforeEach
	void resetDatabase() {
		jdbc.execute("TRUNCATE tagger_canonical_tag_mappings, tagger_import_evidence, "
				+ "tagger_import_tags, tagger_import_runs, cards RESTART IDENTITY CASCADE");
		dao = new TaggerImportDao(jdbc, new ObjectMapper());
		service = new TaggerImportService(
				dao,
				new ScryfallTaggerBulkReader(new ObjectMapper()),
				dataSource,
				new DataSourceTransactionManager(dataSource));
	}

	@AfterAll
	static void stopDatabase() {
		if (postgres != null) {
			postgres.stop();
		}
	}

	@Test
	@DisplayName("Should deduplicate by checksum and Oracle ID, retaining evidence once across printings")
	void shouldImportIdempotentlyByChecksumAndOracleId() throws Exception {
		insertPrinting(UUID.randomUUID(), KNOWN_ORACLE_ID, "Card printing one");
		insertPrinting(UUID.randomUUID(), KNOWN_ORACLE_ID, "Card printing two");
		final Path file = write("first.json", tag(TAG_ID, "card-draw", KNOWN_ORACLE_ID,
				"very_strong", KNOWN_ORACLE_ID.toString(), null));

		final var first = service.importFile(file, 500, 536_870_912L, 100);
		final var repeated = service.importFile(file, 500, 536_870_912L, 100);

		assertThat(first.version()).isEqualTo(1L);
		assertThat(first.evidenceRead()).isEqualTo(1);
		assertThat(first.duplicateEvidence()).isEqualTo(1);
		assertThat(first.unknownOracleCount()).isZero();
		assertThat(repeated.skipped()).isTrue();
		assertThat(repeated.version()).isEqualTo(first.version());
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM tagger_import_runs WHERE status = 'complete'",
				Integer.class)).isEqualTo(1);
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM tagger_import_evidence WHERE oracle_id = ?",
				Integer.class, KNOWN_ORACLE_ID)).isEqualTo(1);
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM cards WHERE oracle_id = ?",
				Integer.class, KNOWN_ORACLE_ID)).isEqualTo(2);
	}

	@Test
	@DisplayName("Should keep prior snapshots and retain unknown Oracle evidence in a new version")
	void shouldVersionEvidenceWithoutDiscardingPreviousSnapshot() throws Exception {
		final Path firstFile = write("first.json", tag(TAG_ID, "card-draw", KNOWN_ORACLE_ID,
				"strong", null, null));
		final var first = service.importFile(firstFile, 500, 536_870_912L, 100);
		final Path nextFile = write("second.json", tag(NEXT_TAG_ID, "removal", UNKNOWN_ORACLE_ID,
				"median", null, null));

		final var second = service.importFile(nextFile, 500, 536_870_912L, 100);

		assertThat(second.version()).isEqualTo(first.version() + 1);
		assertThat(second.unknownOracleCount()).isEqualTo(1);
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM tagger_import_tags", Integer.class)).isEqualTo(2);
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM tagger_import_evidence WHERE oracle_id = ?",
				Integer.class, UNKNOWN_ORACLE_ID)).isEqualTo(1);
		assertThat(jdbc.queryForObject("""
				SELECT COUNT(*) FROM tagger_import_tags t
				JOIN tagger_import_runs r ON r.id = t.run_id
				WHERE r.status = 'complete' AND r.version = ?
				""", Integer.class, first.version())).isEqualTo(1);
	}

	@Test
	@DisplayName("Should not publish a partially valid snapshot")
	void shouldRejectMalformedSnapshotWithoutPublishingRows() throws Exception {
		final Path validFile = write("valid.json", tag(TAG_ID, "card-draw", KNOWN_ORACLE_ID,
				"strong", null, null));
		final var first = service.importFile(validFile, 500, 536_870_912L, 100);
		final Path malformedFile = write("malformed.json", """
				[
				  %s,
				  {"object":"tag","id":"%s","slug":"art","label":"Art","uri":"https://example.test",
				   "type":"illustration","taggings":[]}
				]
				""".formatted(tagObject(TAG_ID, "card-draw", KNOWN_ORACLE_ID, "strong"), NEXT_TAG_ID));

		final var failed = service.importFile(malformedFile, 500, 536_870_912L, 100);

		assertThat(failed.hasFailures()).isTrue();
		assertThat(failed.errors()).isEqualTo(1);
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM tagger_import_runs WHERE status = 'complete'",
				Integer.class)).isEqualTo(1);
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM tagger_import_runs WHERE status = 'failed'",
				Integer.class)).isEqualTo(1);
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM tagger_import_tags t "
				+ "JOIN tagger_import_runs r ON r.id = t.run_id WHERE r.status = 'failed'",
				Integer.class)).isZero();
		assertThat(jdbc.queryForObject("SELECT version FROM tagger_import_runs "
				+ "WHERE status = 'complete' ORDER BY version DESC LIMIT 1", Long.class)).isEqualTo(first.version());
	}

	@Test
	@DisplayName("Should fail an empty snapshot and respect the error-message limit")
	void shouldRejectEmptySnapshotWithBoundedMessage() throws Exception {
		final Path noMessage = write("empty-no-message.json", "[]");
		final var bounded = service.importFile(noMessage, 500, 536_870_912L, 0);
		final Path withMessage = write("empty-with-message.json", "[ ]");
		final var reported = service.importFile(withMessage, 500, 536_870_912L, 1);

		assertThat(bounded.errors()).isEqualTo(1);
		assertThat(bounded.errorMessages()).isEmpty();
		assertThat(reported.errors()).isEqualTo(1);
		assertThat(reported.errorMessages()).containsExactly("Tagger bulk contains no valid tags");
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM tagger_import_runs WHERE status = 'failed'",
				Integer.class)).isEqualTo(2);
	}

	@Test
	@DisplayName("Should flush full batches and persist tags without evidence")
	void shouldFlushEachFullBatch() throws Exception {
		final Path file = write("empty-taggings.json", "[%s,%s]".formatted(
				emptyTag(TAG_ID), emptyTag(NEXT_TAG_ID)));

		final var summary = service.importFile(file, 1, 536_870_912L, 100);

		assertThat(summary.tagsRead()).isEqualTo(2);
		assertThat(summary.evidenceRead()).isZero();
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM tagger_import_tags", Integer.class)).isEqualTo(2);
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM tagger_import_evidence", Integer.class)).isZero();
	}

	@Test
	@DisplayName("Should reject a file larger than the configured maximum")
	void shouldRejectOversizedFileBeforeStartingRun() throws Exception {
		final Path file = write("too-large.json", "[]");

		assertThatThrownBy(() -> service.importFile(file, 1, 1, 100))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("byte limit");
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM tagger_import_runs", Integer.class)).isZero();
	}

	@Test
	@DisplayName("Should reject invalid import bounds before starting a run")
	void shouldRejectInvalidImportBounds() throws Exception {
		final Path file = write("bounds.json", "[]");

		assertThatThrownBy(() -> service.importFile(file, 0, 100, 100))
				.isInstanceOf(IllegalArgumentException.class).hasMessageContaining("batch-size");
		assertThatThrownBy(() -> service.importFile(file, 5001, 100, 100))
				.isInstanceOf(IllegalArgumentException.class).hasMessageContaining("batch-size");
		assertThatThrownBy(() -> service.importFile(file, 1, 100, -1))
				.isInstanceOf(IllegalArgumentException.class).hasMessageContaining("max-errors");
		assertThatThrownBy(() -> service.importFile(file, 1, 0, 100))
				.isInstanceOf(IllegalArgumentException.class).hasMessageContaining("max-bytes");
		assertThatThrownBy(() -> service.importFile(tempDir, 1, 100, 100))
				.isInstanceOf(IllegalArgumentException.class).hasMessageContaining("readable file");
		assertThatThrownBy(() -> service.importFile(null, 1, 100, 100))
				.isInstanceOf(IllegalArgumentException.class).hasMessageContaining("readable file");
	}

	@Test
	@DisplayName("Should report the advisory lock as busy instead of waiting")
	void shouldFailWhenAnotherImporterHoldsLock() throws Exception {
		final Path file = write("locked.json", "[]");
		try (Connection connection = dataSource.getConnection();
				PreparedStatement statement = connection.prepareStatement("SELECT pg_advisory_lock(?)")) {
			statement.setLong(1, 0x4D5447444C4F434BL);
			statement.execute();

			assertThatThrownBy(() -> service.importFile(file, 1, 100, 100))
					.isInstanceOf(IllegalStateException.class).hasMessageContaining("already running");
		}
	}

	@Test
	@DisplayName("Should mark a truncated file as failed before rethrowing")
	void shouldCleanUpAfterTruncatedJson() throws Exception {
		final Path file = write("truncated.json", "[");

		assertThatThrownBy(() -> service.importFile(file, 1, 100, 100))
				.isInstanceOf(java.io.IOException.class);
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM tagger_import_runs WHERE status = 'failed'",
				Integer.class)).isEqualTo(1);
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM tagger_import_tags", Integer.class)).isZero();
	}

	@Test
	@DisplayName("Should make empty DAO batches no-ops and reject completing an unknown run")
	void shouldHandleEmptyDaoOperations() {
		dao.insertBatch(UUID.randomUUID(), java.util.List.of());
		assertThat(dao.countUnknownOracleEvidence(java.util.List.of())).isZero();

		assertThatThrownBy(() -> dao.completeRun(UUID.randomUUID(), 0, 0, 0))
				.isInstanceOf(IllegalStateException.class).hasMessageContaining("could not be completed");
	}

	@Test
	@DisplayName("Should clean up rows left by an abandoned run")
	void shouldFailAndCleanAbandonedRuns() {
		final UUID runId = UUID.randomUUID();
		jdbc.update("""
				INSERT INTO tagger_import_runs(id, sha256, source_name, status)
				VALUES (?, ?, 'abandoned.json', 'importing')
				""", runId, "a".repeat(64));
		jdbc.update("""
				INSERT INTO tagger_import_tags(id, run_id, tagger_tag_id, slug, label, uri, tag_type,
				                               parent_ids, child_ids, aliases)
				VALUES (?, ?, ?, 'draw', 'Draw', 'uri', 'oracle', '[]', '[]', '[]')
				""", UUID.randomUUID(), runId, TAG_ID);
		jdbc.update("""
				INSERT INTO tagger_import_evidence(id, run_id, tagger_tag_id, oracle_id, weight)
				VALUES (?, ?, ?, ?, 'strong')
				""", UUID.randomUUID(), runId, TAG_ID, KNOWN_ORACLE_ID);

		dao.failAbandonedRuns();

		assertThat(jdbc.queryForObject("SELECT status FROM tagger_import_runs WHERE id = ?",
				String.class, runId)).isEqualTo("failed");
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM tagger_import_tags WHERE run_id = ?",
				Integer.class, runId)).isZero();
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM tagger_import_evidence WHERE run_id = ?",
				Integer.class, runId)).isZero();
	}

	@Test
	@DisplayName("Should hash and parse the same bytes when the source changes during import")
	void shouldKeepChecksumBoundToImportedSnapshot() throws Exception {
		final String original = tag(TAG_ID, "original-tag", KNOWN_ORACLE_ID,
				"strong", null, null);
		final String replacement = tag(NEXT_TAG_ID, "replacement-tag", UNKNOWN_ORACLE_ID,
				"weak", null, null);
		final Path file = write("changing-source.json", original);
		final String expectedSha256 = HexFormat.of().formatHex(
				java.security.MessageDigest.getInstance("SHA-256")
						.digest(original.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
		final AtomicReference<Path> stagedPath = new AtomicReference<>();
		final ScryfallTaggerBulkReader changingReader = new ScryfallTaggerBulkReader(new ObjectMapper()) {
			@Override
			public ReadResult read(Path stagedFile, int maxErrors, Consumer<ScryfallTaggerTag> onTag)
					throws java.io.IOException {
				stagedPath.set(stagedFile);
				Files.writeString(file, replacement);
				return super.read(stagedFile, maxErrors, onTag);
			}
		};
		this.service = new TaggerImportService(
				this.dao, changingReader, dataSource, new DataSourceTransactionManager(dataSource));

		final var imported = service.importFile(file, 500, 536_870_912L, 100);

		assertThat(imported.sha256()).isEqualTo(expectedSha256);
		assertThat(jdbc.queryForList("SELECT slug FROM tagger_import_tags WHERE tagger_tag_id = ?",
				String.class, TAG_ID)).containsExactly("original-tag");
		assertThat(stagedPath.get()).doesNotExist();
		Files.writeString(file, original);
		assertThat(service.importFile(file, 500, 536_870_912L, 100).skipped()).isTrue();
	}

	@Test
	@DisplayName("Should preserve the import failure when recording failure also throws")
	void shouldSuppressFailureCleanupException() throws Exception {
		final TaggerImportDao failingCleanupDao = new TaggerImportDao(jdbc, new ObjectMapper()) {
			@Override
			public void failRun(UUID runId, int tagsCount, int evidenceCount, int unknownOracleCount, int errors) {
				super.failRun(runId, tagsCount, evidenceCount, unknownOracleCount, errors);
				throw new IllegalStateException("cleanup warning");
			}
		};
		this.service = new TaggerImportService(
				failingCleanupDao, new ScryfallTaggerBulkReader(new ObjectMapper()),
				dataSource, new DataSourceTransactionManager(dataSource));
		final Path file = write("truncated-with-cleanup-error.json", "[");

		assertThatThrownBy(() -> service.importFile(file, 1, 100, 100))
				.isInstanceOf(java.io.IOException.class)
				.satisfies(failure -> {
					assertThat(failure.getSuppressed()).hasSize(1);
					assertThat(failure.getSuppressed()[0]).isInstanceOf(IllegalStateException.class);
					assertThat(failure.getSuppressed()[0].getMessage()).isEqualTo("cleanup warning");
				});
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM tagger_import_runs WHERE status = 'failed'",
				Integer.class)).isEqualTo(1);
	}

	@Test
	@DisplayName("Should report failure to remove a staged file after publishing its snapshot")
	void shouldSurfaceStagingCleanupFailure() throws Exception {
		final AtomicReference<Path> stagedPath = new AtomicReference<>();
		final ScryfallTaggerBulkReader replacingReader = new ScryfallTaggerBulkReader(new ObjectMapper()) {
			@Override
			public ReadResult read(Path stagedFile, int maxErrors, Consumer<ScryfallTaggerTag> onTag)
					throws java.io.IOException {
				final ReadResult result = super.read(stagedFile, maxErrors, onTag);
				stagedPath.set(stagedFile);
				Files.delete(stagedFile);
				Files.createDirectory(stagedFile);
				Files.writeString(stagedFile.resolve("keep-temp-nonempty"), "test");
				return result;
			}
		};
		this.service = new TaggerImportService(
				this.dao, replacingReader, dataSource, new DataSourceTransactionManager(dataSource));
		final Path file = write("cleanup-failure.json",
				tag(TAG_ID, "cleanup-failure-tag", KNOWN_ORACLE_ID, "strong", null, null));

		try {
			assertThatThrownBy(() -> service.importFile(file, 500, 536_870_912L, 100))
					.isInstanceOf(java.io.IOException.class);
			assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM tagger_import_runs WHERE status = 'complete'",
					Integer.class)).isEqualTo(1);
		}
		finally {
			final Path staged = stagedPath.get();
			if (staged != null && Files.isDirectory(staged)) {
				Files.deleteIfExists(staged.resolve("keep-temp-nonempty"));
				Files.deleteIfExists(staged);
			}
		}
	}

	private void insertPrinting(UUID scryfallId, UUID oracleId, String name) {
		jdbc.update("""
				INSERT INTO cards(scryfall_id, oracle_id, card_name, cmc, type_line, card_type, rarity, image_url)
				VALUES (?, ?, ?, 1, 'Creature', 'creature', 'common', '')
				""", scryfallId, oracleId, name);
	}

	private Path write(String name, String content) throws Exception {
		return Files.writeString(this.tempDir.resolve(name), content);
	}

	private static String tag(UUID tagId, String slug, UUID oracleId, String weight,
			String secondOracleId, String annotation) {
		String taggings = "{\"oracle_id\":\"%s\",\"weight\":\"%s\",\"annotation\":%s}"
				.formatted(oracleId, weight, annotation == null ? "null" : "\"" + annotation + "\"");
		if (secondOracleId != null) {
			taggings += ",{\"oracle_id\":\"%s\",\"weight\":\"%s\",\"annotation\":%s}"
					.formatted(secondOracleId, weight, annotation == null ? "null" : "\"" + annotation + "\"");
		}
		return "[%s]".formatted(tagObject(tagId, slug, taggings));
	}

	private static String tagObject(UUID tagId, String slug, UUID oracleId, String weight) {
		return tagObject(tagId, slug, "{\"oracle_id\":\"%s\",\"weight\":\"%s\",\"annotation\":null}"
				.formatted(oracleId, weight));
	}

	private static String tagObject(UUID tagId, String slug, String taggings) {
		return """
				{"object":"tag","id":"%s","slug":"%s","label":"%s","uri":"https://tagger.scryfall.com/tags/%s",
				 "type":"oracle","description":null,"parent_ids":[],"child_ids":[],"aliases":[],
				 "taggings":[%s]}
				""".formatted(tagId, slug, slug, tagId, taggings).trim();
	}

	private static String emptyTag(UUID tagId) {
		return """
				{"object":"tag","id":"%s","slug":"draw-%s","label":"Draw","uri":"https://example.test",
				 "type":"oracle","taggings":[]}
				""".formatted(tagId, tagId).trim();
	}
}
