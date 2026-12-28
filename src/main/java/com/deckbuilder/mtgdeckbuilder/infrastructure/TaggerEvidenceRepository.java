package com.deckbuilder.mtgdeckbuilder.infrastructure;

import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.CanonicalCardTagNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.CanonicalCardTagConflictException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.TaggerMappingConflictException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.TaggerMappingNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.TaggerTagNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.TaggerVersionNotFoundException;
import com.deckbuilder.mtgdeckbuilder.model.TaggerEvidence;
import com.deckbuilder.mtgdeckbuilder.model.TaggerMapping;
import com.deckbuilder.mtgdeckbuilder.model.TaggerTag;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class TaggerEvidenceRepository {

	private static final TypeReference<List<UUID>> UUID_LIST = new TypeReference<>() {
	};
	private static final TypeReference<List<String>> STRING_LIST = new TypeReference<>() {
	};
	private static final RowMapper<TaggerEvidence> EVIDENCE_ROW = (rs, rowNum) -> new TaggerEvidence(
			rs.getObject("oracle_id", UUID.class), rs.getString("weight"), rs.getString("annotation"));
	private static final RowMapper<TaggerMapping> MAPPING_ROW = (rs, rowNum) -> new TaggerMapping(
			rs.getObject("id", UUID.class), rs.getObject("tagger_tag_id", UUID.class),
			rs.getObject("canonical_tag_id", UUID.class), rs.getString("tag_key"), rs.getString("label"),
			rs.getString("created_by"), rs.getObject("created_at", OffsetDateTime.class),
			rs.getString("revoked_by"), rs.getObject("revoked_at", OffsetDateTime.class));

	private final JdbcTemplate jdbcTemplate;
	private final ObjectMapper objectMapper;

	public Page<TaggerTag> findLatestTags(String query, Pageable pageable) {
		final Snapshot snapshot = latestSnapshot();
		if (snapshot == null) {
			return Page.empty(pageable);
		}
		final String normalizedQuery = query == null ? "" : escapeLike(query.trim().toLowerCase(java.util.Locale.ROOT));
		final String search = "%" + normalizedQuery + "%";
		final int total = this.jdbcTemplate.queryForObject("""
				SELECT count(*) FROM tagger_import_tags
				WHERE run_id = ? AND (? = '' OR lower(slug) LIKE ? ESCAPE '!'
				                     OR lower(label) LIKE ? ESCAPE '!')
				""", Integer.class, snapshot.id(), normalizedQuery, search, search);
		final List<TaggerTag> items = this.jdbcTemplate.query("""
				SELECT tagger_tag_id, slug, label, uri, tag_type, description,
				       parent_ids::text AS parent_ids, child_ids::text AS child_ids, aliases::text AS aliases
				FROM tagger_import_tags
				WHERE run_id = ? AND (? = '' OR lower(slug) LIKE ? ESCAPE '!'
				                     OR lower(label) LIKE ? ESCAPE '!')
				ORDER BY label, slug, tagger_tag_id
				LIMIT ? OFFSET ?
				""", (rs, rowNum) -> new TaggerTag(rs.getObject("tagger_tag_id", UUID.class), snapshot.version(),
				rs.getString("slug"), rs.getString("label"), rs.getString("uri"), rs.getString("tag_type"),
				rs.getString("description"), readJson(rs.getString("parent_ids"), UUID_LIST),
				readJson(rs.getString("child_ids"), UUID_LIST), readJson(rs.getString("aliases"), STRING_LIST)),
				snapshot.id(), normalizedQuery, search, search, pageable.getPageSize(), pageable.getOffset());
		return new PageImpl<>(items, pageable, total);
	}

	public Page<TaggerEvidence> findEvidence(UUID taggerTagId, UUID oracleId, Long version, Pageable pageable) {
		final Snapshot snapshot = version == null ? latestSnapshot() : snapshot(version);
		if (snapshot == null) {
			throw new TaggerVersionNotFoundException();
		}
		if (!tagExists(snapshot.id(), taggerTagId)) {
			throw new TaggerTagNotFoundException(taggerTagId);
		}
		final int total = oracleId == null
				? this.jdbcTemplate.queryForObject("""
						SELECT count(*) FROM tagger_import_evidence
						WHERE run_id = ? AND tagger_tag_id = ?
						""", Integer.class, snapshot.id(), taggerTagId)
				: this.jdbcTemplate.queryForObject("""
						SELECT count(*) FROM tagger_import_evidence
						WHERE run_id = ? AND tagger_tag_id = ? AND oracle_id = ?
						""", Integer.class, snapshot.id(), taggerTagId, oracleId);
		final List<TaggerEvidence> items = oracleId == null
				? this.jdbcTemplate.query("""
						SELECT oracle_id, weight, annotation FROM tagger_import_evidence
						WHERE run_id = ? AND tagger_tag_id = ?
						ORDER BY oracle_id LIMIT ? OFFSET ?
						""", EVIDENCE_ROW, snapshot.id(), taggerTagId, pageable.getPageSize(), pageable.getOffset())
				: this.jdbcTemplate.query("""
						SELECT oracle_id, weight, annotation FROM tagger_import_evidence
						WHERE run_id = ? AND tagger_tag_id = ? AND oracle_id = ?
						ORDER BY oracle_id LIMIT ? OFFSET ?
						""", EVIDENCE_ROW, snapshot.id(), taggerTagId, oracleId, pageable.getPageSize(),
						pageable.getOffset());
		return new PageImpl<>(items, pageable, total);
	}

	public Page<TaggerMapping> findMappings(UUID taggerTagId, Pageable pageable) {
		requireExternalTag(taggerTagId);
		final int total = this.jdbcTemplate.queryForObject("""
				SELECT count(*) FROM tagger_canonical_tag_mappings WHERE tagger_tag_id = ?
				""", Integer.class, taggerTagId);
		final List<TaggerMapping> items = this.jdbcTemplate.query("""
				SELECT mapping.id, mapping.tagger_tag_id, mapping.canonical_tag_id,
				       tag.tag_key, tag.label, mapping.created_by, mapping.created_at,
				       mapping.revoked_by, mapping.revoked_at
				FROM tagger_canonical_tag_mappings mapping
				JOIN canonical_card_tags tag ON tag.id = mapping.canonical_tag_id
				WHERE mapping.tagger_tag_id = ?
				ORDER BY mapping.created_at, mapping.id
				LIMIT ? OFFSET ?
				""", MAPPING_ROW, taggerTagId, pageable.getPageSize(), pageable.getOffset());
		return new PageImpl<>(items, pageable, total);
	}

	@Transactional
	public TaggerMapping upsertMapping(UUID taggerTagId, UUID canonicalTagId, String actor) {
		requireExternalTag(taggerTagId);
		final String canonicalStatus;
		try {
			canonicalStatus = this.jdbcTemplate.queryForObject("""
					SELECT status FROM canonical_card_tags WHERE id = ? FOR UPDATE
					""", String.class, canonicalTagId);
		} catch (EmptyResultDataAccessException ex) {
			throw new CanonicalCardTagNotFoundException(canonicalTagId);
		}
		if (!"active".equals(canonicalStatus)) {
			throw new CanonicalCardTagConflictException("Only active canonical tags can be mapped");
		}
		final List<UUID> activeMappings = this.jdbcTemplate.query("""
				SELECT id FROM tagger_canonical_tag_mappings
				WHERE tagger_tag_id = ? AND canonical_tag_id = ? AND revoked_at IS NULL
				""", (rs, rowNum) -> rs.getObject("id", UUID.class), taggerTagId, canonicalTagId);
		final UUID mappingId;
		if (activeMappings.isEmpty()) {
			mappingId = UUID.randomUUID();
			try {
				this.jdbcTemplate.update("""
						INSERT INTO tagger_canonical_tag_mappings(id, tagger_tag_id, canonical_tag_id, created_by, created_at)
						VALUES (?, ?, ?, ?, now())
						""", mappingId, taggerTagId, canonicalTagId, actor);
			} catch (DuplicateKeyException ex) {
				throw new TaggerMappingConflictException();
			}
		} else {
			mappingId = activeMappings.getFirst();
		}
		return this.jdbcTemplate.queryForObject("""
				SELECT mapping.id, mapping.tagger_tag_id, mapping.canonical_tag_id,
				       tag.tag_key, tag.label, mapping.created_by, mapping.created_at,
				       mapping.revoked_by, mapping.revoked_at
				FROM tagger_canonical_tag_mappings mapping
				JOIN canonical_card_tags tag ON tag.id = mapping.canonical_tag_id
				WHERE mapping.id = ?
				""", MAPPING_ROW, mappingId);
	}

	@Transactional
	public void revokeMapping(UUID taggerTagId, UUID canonicalTagId, String actor) {
		requireExternalTag(taggerTagId);
		final int changed = this.jdbcTemplate.update("""
				UPDATE tagger_canonical_tag_mappings
				SET revoked_by = ?, revoked_at = now()
				WHERE tagger_tag_id = ? AND canonical_tag_id = ? AND revoked_at IS NULL
				""", actor, taggerTagId, canonicalTagId);
		if (changed > 0) {
			return;
		}
		final Boolean exists = this.jdbcTemplate.queryForObject("""
				SELECT EXISTS (SELECT 1 FROM tagger_canonical_tag_mappings
				               WHERE tagger_tag_id = ? AND canonical_tag_id = ?)
				""", Boolean.class, taggerTagId, canonicalTagId);
		if (!Boolean.TRUE.equals(exists)) {
			throw new TaggerMappingNotFoundException();
		}
	}

	private Snapshot latestSnapshot() {
		final List<Snapshot> snapshots = this.jdbcTemplate.query("""
				SELECT id, version FROM tagger_import_runs
				WHERE status = 'complete' ORDER BY version DESC LIMIT 1
				""", (rs, rowNum) -> new Snapshot(rs.getObject("id", UUID.class), rs.getLong("version")));
		return snapshots.isEmpty() ? null : snapshots.getFirst();
	}

	private Snapshot snapshot(long version) {
		final List<Snapshot> snapshots = this.jdbcTemplate.query("""
				SELECT id, version FROM tagger_import_runs
				WHERE status = 'complete' AND version = ?
				""", (rs, rowNum) -> new Snapshot(rs.getObject("id", UUID.class), rs.getLong("version")), version);
		return snapshots.isEmpty() ? null : snapshots.getFirst();
	}

	private boolean tagExists(UUID runId, UUID taggerTagId) {
		return Boolean.TRUE.equals(this.jdbcTemplate.queryForObject("""
				SELECT EXISTS (SELECT 1 FROM tagger_import_tags WHERE run_id = ? AND tagger_tag_id = ?)
				""", Boolean.class, runId, taggerTagId));
	}

	private void requireExternalTag(UUID taggerTagId) {
		final Boolean exists = this.jdbcTemplate.queryForObject("""
				SELECT EXISTS (
					SELECT 1 FROM tagger_import_tags tag
					JOIN tagger_import_runs run ON run.id = tag.run_id
					WHERE tag.tagger_tag_id = ? AND run.status = 'complete'
				)
				""", Boolean.class, taggerTagId);
		if (!Boolean.TRUE.equals(exists)) {
			throw new TaggerTagNotFoundException(taggerTagId);
		}
	}

	private <T> T readJson(String value, TypeReference<T> type) {
		try {
			return this.objectMapper.readValue(value, type);
		} catch (JacksonException ex) {
			throw new IllegalStateException("Stored Tagger JSON is invalid", ex);
		}
	}

	private static String escapeLike(String value) {
		return value.replace("!", "!!").replace("%", "!%").replace("_", "!_");
	}

	private record Snapshot(UUID id, long version) {
	}
}
