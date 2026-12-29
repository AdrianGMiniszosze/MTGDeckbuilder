package com.deckbuilder.mtgdeckbuilder.application.tagging;

import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingModelFace;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingModelRequest;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingModelResponse;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingVocabularyEntry;
import tools.jackson.databind.ObjectMapper;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Deterministic offline client for tests and local dry runs of the pipeline.
 * It never opens a network connection and produces a valid recommendation
 * for the first active vocabulary entry when a usable face exists.
 */
public class StubTaggingModelClient implements TaggingModelClient {
	private static final int MAX_EXCERPT_CHARACTERS = 200;
	private final ObjectMapper objectMapper = new ObjectMapper();

	@Override
	public String provider() {
		return TaggingModelClientProperties.STUB;
	}

	@Override
	public String model() {
		return TaggingModelClientProperties.STUB;
	}

	@Override
	public TaggingModelResponse generate(TaggingModelRequest request) {
		Objects.requireNonNull(request, "request");
		final TaggingVocabularyEntry selectedTag = selectTag(request);
		final TaggingModelFace selectedFace = selectFace(request);
		final boolean assign = selectedTag != null && selectedFace != null;

		final Map<String, Object> identity = new LinkedHashMap<>();
		identity.put("oracle_id", request.oracleId() == null ? null : request.oracleId().toString());
		identity.put("card_id", request.cardId());

		final Map<String, Object> output = new LinkedHashMap<>();
		output.put("playbook_version", request.playbookVersion());
		output.put("card_identity", identity);
		output.put("assignments", assign ? List.of(assignment(selectedTag, selectedFace)) : List.of());
		output.put("abstain", !assign);
		output.put("review_note", null);
		output.put("vocabulary_gaps", List.of());
		return new TaggingModelResponse(this.objectMapper.writeValueAsString(output));
	}

	private static TaggingVocabularyEntry selectTag(TaggingModelRequest request) {
		for (final TaggingVocabularyEntry entry : request.vocabulary()) {
			if (entry.active() && entry.id() != null) {
				return entry;
			}
		}
		return null;
	}

	private static TaggingModelFace selectFace(TaggingModelRequest request) {
		for (final TaggingModelFace face : request.faces()) {
			if (face.name() != null && face.oracleText() != null && !face.oracleText().isBlank()) {
				return face;
			}
		}
		return null;
	}

	private static Map<String, Object> assignment(TaggingVocabularyEntry tag, TaggingModelFace face) {
		final String stripped = face.oracleText().strip();
		final String excerpt = stripped.length() > MAX_EXCERPT_CHARACTERS
				? stripped.substring(0, MAX_EXCERPT_CHARACTERS).strip()
				: stripped;
		final Map<String, Object> assignment = new LinkedHashMap<>();
		assignment.put("tag_id", tag.id().toString());
		assignment.put("intensity", "medium");
		assignment.put("confidence", "low");
		assignment.put("evidence", face.name() + ": " + excerpt);
		return assignment;
	}
}
