package com.deckbuilder.mtgdeckbuilder.infrastructure.tagging;

import com.deckbuilder.mtgdeckbuilder.application.tagging.TaggingHistoryReader;
import com.deckbuilder.mtgdeckbuilder.application.tagging.TaggingIdentity;
import com.deckbuilder.mtgdeckbuilder.application.tagging.TaggingPriorResult;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Repository
public class JdbcTaggingHistoryReader implements TaggingHistoryReader {
	private final JdbcTemplate jdbc;

	public JdbcTaggingHistoryReader(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public Map<TaggingIdentity, TaggingPriorResult> latestSuccessful() {
		return this.jdbc.query("""
				SELECT DISTINCT ON (item.oracle_id, item.fallback_card_id)
				       item.oracle_id, item.fallback_card_id, item.outcome, item.content_fingerprint,
				       run.provider, run.model, run.playbook_version, run.vocabulary_fingerprint
				FROM tagging_run_items item
				JOIN tagging_runs run ON run.id = item.run_id
				ORDER BY item.oracle_id, item.fallback_card_id, item.created_at DESC
				""", rs -> {
			final Map<TaggingIdentity, TaggingPriorResult> results = new HashMap<>();
			while (rs.next()) {
				final UUID oracleId = rs.getObject("oracle_id", UUID.class);
				final Long fallbackCardId = rs.getObject("fallback_card_id", Long.class);
				results.put(new TaggingIdentity(oracleId, fallbackCardId),
						new TaggingPriorResult(rs.getString("outcome"), rs.getString("content_fingerprint"),
								rs.getString("provider"), rs.getString("model"),
								rs.getString("playbook_version"), rs.getString("vocabulary_fingerprint")));
			}
			return results;
		});
	}
}
