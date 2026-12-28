package com.deckbuilder.mtgdeckbuilder.infrastructure.tagging;

import com.deckbuilder.mtgdeckbuilder.application.tagging.TaggingHistoryReader;
import com.deckbuilder.mtgdeckbuilder.application.tagging.TaggingIdentity;
import com.deckbuilder.mtgdeckbuilder.application.tagging.TaggingPriorResult;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Repository
public class JdbcTaggingHistoryReader implements TaggingHistoryReader {
	private final NamedParameterJdbcTemplate jdbc;

	public JdbcTaggingHistoryReader(NamedParameterJdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public Map<TaggingIdentity, TaggingPriorResult> latestSuccessful(Collection<TaggingIdentity> identities) {
		final Map<TaggingIdentity, TaggingPriorResult> results = new HashMap<>();
		final List<UUID> oracleIds = new ArrayList<>();
		final List<Long> cardIds = new ArrayList<>();
		for (final TaggingIdentity identity : identities) {
			if (identity.oracleId() != null) {
				oracleIds.add(identity.oracleId());
			} else if (identity.fallbackCardId() != null) {
				cardIds.add(identity.fallbackCardId());
			}
		}
		if (!oracleIds.isEmpty()) {
			final List<PriorRow> rows = this.jdbc.query("""
					SELECT DISTINCT ON (item.oracle_id)
					       item.oracle_id, item.fallback_card_id, item.outcome, item.content_fingerprint,
					       run.provider, run.model, run.playbook_version, run.vocabulary_fingerprint
					FROM tagging_run_items item
					JOIN tagging_runs run ON run.id = item.run_id
					WHERE item.oracle_id IN (:oracleIds)
					ORDER BY item.oracle_id, item.created_at DESC, item.id DESC
					""", new MapSqlParameterSource("oracleIds", oracleIds), (rs, row) -> new PriorRow(
					rs.getObject("oracle_id", UUID.class), rs.getObject("fallback_card_id", Long.class), prior(rs)));
			for (final PriorRow row : rows) {
				results.put(new TaggingIdentity(row.oracleId(), row.fallbackCardId()), row.prior());
			}
		}
		if (!cardIds.isEmpty()) {
			final List<PriorRow> rows = this.jdbc.query("""
					SELECT DISTINCT ON (item.fallback_card_id)
					       item.oracle_id, item.fallback_card_id, item.outcome, item.content_fingerprint,
					       run.provider, run.model, run.playbook_version, run.vocabulary_fingerprint
					FROM tagging_run_items item
					JOIN tagging_runs run ON run.id = item.run_id
					WHERE item.fallback_card_id IN (:cardIds)
					ORDER BY item.fallback_card_id, item.created_at DESC, item.id DESC
					""", new MapSqlParameterSource("cardIds", cardIds), (rs, row) -> new PriorRow(
					rs.getObject("oracle_id", UUID.class), rs.getObject("fallback_card_id", Long.class), prior(rs)));
			for (final PriorRow row : rows) {
				results.put(new TaggingIdentity(row.oracleId(), row.fallbackCardId()), row.prior());
			}
		}
		return results;
	}

	private static TaggingPriorResult prior(java.sql.ResultSet rs) throws java.sql.SQLException {
		return new TaggingPriorResult(rs.getString("outcome"), rs.getString("content_fingerprint"),
				rs.getString("provider"), rs.getString("model"),
				rs.getString("playbook_version"), rs.getString("vocabulary_fingerprint"));
	}

	private record PriorRow(UUID oracleId, Long fallbackCardId, TaggingPriorResult prior) {
	}
}
