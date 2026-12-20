package com.deckbuilder.mtgdeckbuilder.infrastructure.importer;

import com.deckbuilder.mtgdeckbuilder.model.ScryfallTaggerEvidence;
import com.deckbuilder.mtgdeckbuilder.model.ScryfallTaggerTag;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Array;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Batched persistence for immutable Tagger snapshots.
 */
@Repository
@Profile("import")
public class TaggerImportDao {

	private static final String FIND_COMPLETED_VERSION = """
			SELECT version FROM tagger_import_runs WHERE sha256 = ? AND status = 'complete'
			""";
	private static final String BEGIN_RUN = """
			INSERT INTO tagger_import_runs(id, sha256, source_name, status)
			VALUES (?, ?, ?, 'importing')
			RETURNING version
			""";
	private static final String INSERT_TAG = """
			INSERT INTO tagger_import_tags(
			    id, run_id, tagger_tag_id, slug, label, uri, tag_type, description,
			    parent_ids, child_ids, aliases
			) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?::jsonb, ?::jsonb)
			""";
	private static final String INSERT_EVIDENCE = """
			INSERT INTO tagger_import_evidence(id, run_id, tagger_tag_id, oracle_id, weight, annotation)
			VALUES (?, ?, ?, ?, ?, ?)
			""";
	private static final String COUNT_UNKNOWN_ORACLES = """
			SELECT COUNT(*)
			  FROM unnest(?::uuid[]) AS candidates(oracle_id)
			 WHERE NOT EXISTS (SELECT 1 FROM cards c WHERE c.oracle_id = candidates.oracle_id)
			""";
	private static final String COMPLETE_RUN = """
			UPDATE tagger_import_runs
			   SET status = 'complete', tags_count = ?, evidence_count = ?,
			       unknown_oracle_count = ?, error_count = 0, completed_at = now()
			 WHERE id = ? AND status = 'importing'
			""";
	private static final String DELETE_RUN_EVIDENCE = "DELETE FROM tagger_import_evidence WHERE run_id = ?";
	private static final String DELETE_RUN_TAGS = "DELETE FROM tagger_import_tags WHERE run_id = ?";
	private static final String FAIL_RUN = """
			UPDATE tagger_import_runs
			   SET status = 'failed', tags_count = ?, evidence_count = ?,
			       unknown_oracle_count = ?, error_count = ?, completed_at = now()
			 WHERE id = ? AND status = 'importing'
			""";

	private final JdbcTemplate jdbcTemplate;
	private final ObjectMapper objectMapper;

	public TaggerImportDao(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
		this.jdbcTemplate = jdbcTemplate;
		this.objectMapper = objectMapper;
	}

	public Optional<Long> findCompletedVersion(String sha256) {
		final List<Long> versions = this.jdbcTemplate.query(
				FIND_COMPLETED_VERSION,
				(resultSet, rowNumber) -> resultSet.getLong("version"),
				sha256);
		return versions.stream().findFirst();
	}

	public long beginRun(UUID id, String sha256, String sourceName) {
		final Long version = this.jdbcTemplate.queryForObject(
				BEGIN_RUN,
				(resultSet, rowNumber) -> resultSet.getLong("version"),
				id,
				sha256,
				sourceName);
		if (version == null) {
			throw new IllegalStateException("Tagger import run did not receive a version");
		}
		return version;
	}

	public void insertBatch(UUID runId, List<ScryfallTaggerTag> tags) {
		if (tags.isEmpty()) {
			return;
		}
		this.jdbcTemplate.batchUpdate(INSERT_TAG, tags, tags.size(), (statement, tag) -> {
			statement.setObject(1, UUID.randomUUID());
			statement.setObject(2, runId);
			statement.setObject(3, tag.id());
			statement.setString(4, tag.slug());
			statement.setString(5, tag.label());
			statement.setString(6, tag.uri());
			statement.setString(7, tag.type());
			statement.setString(8, tag.description());
			statement.setString(9, json(tag.parentIds()));
			statement.setString(10, json(tag.childIds()));
			statement.setString(11, json(tag.aliases()));
		});

		final List<EvidenceRow> evidence = new ArrayList<>();
		for (final ScryfallTaggerTag tag : tags) {
			for (final ScryfallTaggerEvidence tagging : tag.taggings()) {
				evidence.add(new EvidenceRow(tag.id(), tagging));
			}
		}
		if (!evidence.isEmpty()) {
			this.jdbcTemplate.batchUpdate(INSERT_EVIDENCE, evidence, evidence.size(), (statement, row) -> {
				statement.setObject(1, UUID.randomUUID());
				statement.setObject(2, runId);
				statement.setObject(3, row.tagId());
				statement.setObject(4, row.evidence().oracleId());
				statement.setString(5, row.evidence().weight());
				statement.setString(6, row.evidence().annotation());
			});
		}
	}

	public int countUnknownOracleEvidence(List<UUID> oracleIds) {
		if (oracleIds.isEmpty()) {
			return 0;
		}
		return this.jdbcTemplate.execute((ConnectionCallback<Integer>) connection -> {
			final Array oracleIdArray = connection.createArrayOf("uuid", oracleIds.toArray(UUID[]::new));
			try (PreparedStatement statement = connection.prepareStatement(COUNT_UNKNOWN_ORACLES)) {
				statement.setArray(1, oracleIdArray);
				try (ResultSet resultSet = statement.executeQuery()) {
					return resultSet.next() ? resultSet.getInt(1) : 0;
				}
			}
			finally {
				oracleIdArray.free();
			}
		});
	}

	public void completeRun(UUID runId, int tagsCount, int evidenceCount, int unknownOracleCount) {
		final int updated = this.jdbcTemplate.update(
				COMPLETE_RUN, tagsCount, evidenceCount, unknownOracleCount, runId);
		if (updated != 1) {
			throw new IllegalStateException("Tagger import run could not be completed");
		}
	}

	public void failRun(UUID runId, int tagsCount, int evidenceCount, int unknownOracleCount, int errors) {
		this.jdbcTemplate.update(DELETE_RUN_EVIDENCE, runId);
		this.jdbcTemplate.update(DELETE_RUN_TAGS, runId);
		this.jdbcTemplate.update(FAIL_RUN, tagsCount, evidenceCount, unknownOracleCount, errors, runId);
	}

	public void failAbandonedRuns() {
		this.jdbcTemplate.update("""
				DELETE FROM tagger_import_evidence e
				USING tagger_import_runs r
				WHERE e.run_id = r.id AND r.status = 'importing'
				""");
		this.jdbcTemplate.update("""
				DELETE FROM tagger_import_tags t
				USING tagger_import_runs r
				WHERE t.run_id = r.id AND r.status = 'importing'
				""");
		this.jdbcTemplate.update("""
				UPDATE tagger_import_runs
				   SET status = 'failed', error_count = error_count + 1, completed_at = now()
				 WHERE status = 'importing'
				""");
	}

	private String json(Object value) {
		try {
			return this.objectMapper.writeValueAsString(value);
		}
		catch (JsonProcessingException ex) {
			throw new IllegalStateException("Could not serialize Tagger evidence metadata", ex);
		}
	}

	private record EvidenceRow(UUID tagId, ScryfallTaggerEvidence evidence) {
	}
}
