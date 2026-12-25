package com.deckbuilder.mtgdeckbuilder.infrastructure.tagging;

import com.deckbuilder.mtgdeckbuilder.application.tagging.TaggingCardInput;
import com.deckbuilder.mtgdeckbuilder.application.tagging.TaggingCardSource;
import com.deckbuilder.mtgdeckbuilder.application.tagging.TaggingRequestBuilder;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingModelFace;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingRunRequest;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingVocabularyEntry;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Repository
public class JdbcTaggingCardSource implements TaggingCardSource {
	private static final int QUERY_BATCH_SIZE = 500;
	private static final RowMapper<Candidate> CANDIDATE_MAPPER = JdbcTaggingCardSource::candidate;
	private final NamedParameterJdbcTemplate jdbc;
	private final TaggingRequestBuilder requestBuilder;

	public JdbcTaggingCardSource(NamedParameterJdbcTemplate jdbc, TaggingRequestBuilder requestBuilder) {
		this.jdbc = jdbc;
		this.requestBuilder = requestBuilder;
	}

	@Override
	public List<TaggingCardInput> load(TaggingRunRequest request, List<TaggingVocabularyEntry> vocabulary) {
		final List<Candidate> candidates = candidates(request);
		final Map<Long, List<TaggingModelFace>> faces = loadFaces(candidates);
		final Map<Long, List<String>> keywords = loadKeywords(candidates);
		final List<TaggingCardInput> results = new ArrayList<>();
		for (final Candidate candidate : candidates) {
			List<TaggingModelFace> cardFaces = faces.getOrDefault(candidate.id(), List.of());
			if (cardFaces.isEmpty()) {
				cardFaces = List.of(new TaggingModelFace(0, candidate.name(),
						candidate.cardText(), candidate.typeLine()));
			}
			cardFaces = cardFaces.stream().sorted(Comparator.comparingInt(TaggingModelFace::index)).toList();
			final var modelRequest = this.requestBuilder.build(candidate.oracleId(),
					candidate.oracleId() == null ? candidate.id() : null, candidate.layout(),
					cardFaces, keywords.getOrDefault(candidate.id(), List.of()), vocabulary);
			results.add(new TaggingCardInput(modelRequest, fingerprint(modelRequest)));
		}
		return List.copyOf(results);
	}

	private List<Candidate> candidates(TaggingRunRequest request) {
		final String retryFilter = request.retryFailedRunId() == null ? "" : """
				  AND EXISTS (
				      SELECT 1 FROM tagging_run_items failed
				      WHERE failed.run_id = :retry_run_id AND failed.outcome = 'failed'
				        AND ((c.oracle_id IS NOT NULL AND failed.oracle_id = c.oracle_id)
				          OR (c.oracle_id IS NULL AND failed.fallback_card_id = c.id))
				  )
				""";
		final String limit = request.limit() == null ? "" : " LIMIT :limit";
		final String sql = """
				SELECT id, oracle_id, card_name, card_text, type_line, layout
				FROM (
				    SELECT DISTINCT ON (COALESCE(c.oracle_id::text, 'card:' || c.id::text))
				           c.id, c.oracle_id, c.card_name, c.card_text, c.type_line, c.layout,
				           c.imported_at
				    FROM cards c
				    WHERE c.is_obsolete = FALSE
				""" + retryFilter + """
				    ORDER BY COALESCE(c.oracle_id::text, 'card:' || c.id::text),
				             c.imported_at DESC, c.id DESC
				) current_cards
				ORDER BY oracle_id NULLS LAST, id
				""" + limit;
		final MapSqlParameterSource params = new MapSqlParameterSource();
		if (request.retryFailedRunId() != null) {
			params.addValue("retry_run_id", request.retryFailedRunId());
		}
		if (request.limit() != null) {
			params.addValue("limit", request.limit());
		}
		return this.jdbc.query(sql, params, CANDIDATE_MAPPER);
	}

	private Map<Long, List<TaggingModelFace>> loadFaces(List<Candidate> candidates) {
		final Map<Long, List<TaggingModelFace>> result = new LinkedHashMap<>();
		for (int start = 0; start < candidates.size(); start += QUERY_BATCH_SIZE) {
			final List<Long> ids = candidates.subList(start, Math.min(start + QUERY_BATCH_SIZE, candidates.size()))
					.stream().map(Candidate::id).toList();
			this.jdbc.query("""
					SELECT card_id, face_index, name, oracle_text, type_line
					FROM card_faces WHERE card_id IN (:ids) ORDER BY card_id, face_index
					""", new MapSqlParameterSource("ids", ids), rs -> {
				final long cardId = rs.getLong("card_id");
				result.computeIfAbsent(cardId, ignored -> new ArrayList<>()).add(
						new TaggingModelFace(rs.getInt("face_index"), rs.getString("name"),
								rs.getString("oracle_text"), rs.getString("type_line")));
			});
		}
		return result;
	}

	private Map<Long, List<String>> loadKeywords(List<Candidate> candidates) {
		final Map<Long, List<String>> result = new LinkedHashMap<>();
		for (int start = 0; start < candidates.size(); start += QUERY_BATCH_SIZE) {
			final List<Long> ids = candidates.subList(start, Math.min(start + QUERY_BATCH_SIZE, candidates.size()))
					.stream().map(Candidate::id).toList();
			this.jdbc.query("""
					SELECT card_id, keyword FROM card_keywords
					WHERE card_id IN (:ids) ORDER BY card_id, keyword
					""", new MapSqlParameterSource("ids", ids), rs -> {
				result.computeIfAbsent(rs.getLong("card_id"), ignored -> new ArrayList<>())
						.add(rs.getString("keyword"));
			});
		}
		return result;
	}

	private static Candidate candidate(ResultSet rs, int row) throws SQLException {
		return new Candidate(rs.getLong("id"), rs.getObject("oracle_id", UUID.class),
				rs.getString("card_name"), rs.getString("card_text"),
				rs.getString("type_line"), rs.getString("layout"));
	}

	private static String fingerprint(com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingModelRequest request) {
		try {
			final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
			try (DataOutputStream data = new DataOutputStream(bytes)) {
				write(data, request.layout());
				data.writeInt(request.faces().size());
				for (final TaggingModelFace face : request.faces()) {
					data.writeInt(face.index());
					write(data, face.name());
					write(data, face.typeLine());
					write(data, face.oracleText());
				}
				data.writeInt(request.keywords().size());
				for (final String keyword : request.keywords()) {
					write(data, keyword);
				}
			}
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray()));
		} catch (IOException | NoSuchAlgorithmException exception) {
			throw new IllegalStateException("CARD_INPUT_INVALID");
		}
	}

	private static void write(DataOutputStream data, String value) throws IOException {
		if (value == null) {
			data.writeInt(-1);
		} else {
			final byte[] encoded = value.getBytes(StandardCharsets.UTF_8);
			data.writeInt(encoded.length);
			data.write(encoded);
		}
	}

	private record Candidate(Long id, UUID oracleId, String name, String cardText, String typeLine, String layout) {
	}
}
