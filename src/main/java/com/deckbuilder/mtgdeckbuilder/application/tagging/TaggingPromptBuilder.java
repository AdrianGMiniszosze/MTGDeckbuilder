package com.deckbuilder.mtgdeckbuilder.application.tagging;

import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingModelFace;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingModelRequest;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingVocabularyEntry;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Builds a deterministic chat prompt from the tagging request without
 * including provider credentials or relying on unordered collections.
 */
final class TaggingPromptBuilder {
	private static final String OUTPUT_CONTRACT = """
			Return only one JSON object (no markdown fences or extra text) with exactly these fields:
			{"playbook_version":"...","card_identity":{"oracle_id":"UUID or null","card_id":null or number},
			 "assignments":[{"tag_id":"UUID from the active vocabulary","intensity":"strong|medium|weak",
			 "confidence":"high|medium|low","evidence":"<exact face name>: <literal Oracle excerpt>"}],
			 "abstain":false,"review_note":null or string,
			 "vocabulary_gaps":[{"suggested_key":"short key or null","explanation":"short reason"}]}
			Use only tag_id values from the active vocabulary. abstain=true requires assignments=[].
			Keep evidence literal and short; at most 20 assignments, 2000 evidence characters, 500 review-note characters,
			and 3 vocabulary gaps (each explanation at most 200 characters).
			""";

	private final ObjectMapper objectMapper;

	TaggingPromptBuilder(ObjectMapper objectMapper) {
		this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper");
	}

	Prompt build(TaggingModelRequest request) {
		final String system = "Tagging playbook version " + Objects.toString(request.playbookVersion(), "") + ":\n"
				+ Objects.toString(request.playbook(), "") + "\n\n" + OUTPUT_CONTRACT;

		final Map<String, Object> identity = new LinkedHashMap<>();
		identity.put("oracle_id", request.oracleId() == null ? null : request.oracleId().toString());
		identity.put("card_id", request.cardId());

		final List<Map<String, Object>> faces = new ArrayList<>();
		request.faces().stream().sorted(Comparator.comparingInt(TaggingModelFace::index)).forEach(face -> {
			final Map<String, Object> item = new LinkedHashMap<>();
			item.put("index", face.index());
			item.put("name", face.name());
			item.put("oracle_text", face.oracleText());
			item.put("type_line", face.typeLine());
			faces.add(item);
		});

		final List<Map<String, Object>> vocabulary = new ArrayList<>();
		request.vocabulary().stream().filter(TaggingVocabularyEntry::active).forEach(entry -> {
			final Map<String, Object> item = new LinkedHashMap<>();
			item.put("tag_id", entry.id());
			item.put("key", entry.key());
			item.put("family", entry.family());
			item.put("label", entry.label());
			item.put("definition", entry.definition());
			vocabulary.add(item);
		});

		final Map<String, Object> input = new LinkedHashMap<>();
		input.put("playbook_version", request.playbookVersion());
		input.put("card_identity", identity);
		input.put("layout", request.layout());
		input.put("keywords", request.keywords());
		input.put("faces", faces);
		input.put("vocabulary", vocabulary);

		return new Prompt(system, this.objectMapper.writeValueAsString(input));
	}

	record Prompt(String system, String user) {
	}
}
