package com.deckbuilder.mtgdeckbuilder.application.tagging;

import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingModelFace;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingModelRequest;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingVocabularyEntry;
import com.deckbuilder.mtgdeckbuilder.model.tagging.ValidatedTaggingOutput;
import com.deckbuilder.mtgdeckbuilder.model.tagging.ValidatedTaggingOutput.TaggingAssignment;
import com.deckbuilder.mtgdeckbuilder.model.tagging.ValidatedTaggingOutput.TaggingVocabularyGap;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonParser;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.core.json.JsonFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

@Component
public class TaggingOutputValidator {
	private static final int MAX_OUTPUT_CHARACTERS = 16_384;
	private static final Pattern SLUG = Pattern.compile("[a-z0-9]+(?:-[a-z0-9]+)*");
	private final ObjectMapper objectMapper = new ObjectMapper(
			JsonFactory.builder().enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION).build());

	public ValidatedTaggingOutput validate(String rawJson, TaggingModelRequest request) {
		if (rawJson == null || request == null || rawJson.length() > MAX_OUTPUT_CHARACTERS) {
			throw invalid();
		}
		try (JsonParser parser = this.objectMapper.createParser(rawJson)) {
			final JsonNode root = this.objectMapper.readTree(parser);
			if (parser.nextToken() != null) {
				throw invalid();
			}
			requireFields(root, Set.of("playbook_version", "card_identity", "assignments",
					"abstain", "review_note", "vocabulary_gaps"));
			if (!request.playbookVersion().equals(text(root.get("playbook_version")))
					|| !root.get("abstain").isBoolean()) {
				throw invalid();
			}

			final JsonNode identity = root.get("card_identity");
			requireFields(identity, Set.of("oracle_id", "card_id"));
			final UUID oracleId = nullableUuid(identity.get("oracle_id"));
			final Long cardId = nullableLong(identity.get("card_id"));
			if ((oracleId == null) == (cardId == null)
					|| !java.util.Objects.equals(request.oracleId(), oracleId)
					|| !java.util.Objects.equals(request.cardId(), cardId)) {
				throw invalid();
			}

			final List<TaggingAssignment> assignments = assignments(root.get("assignments"), request);
			final boolean abstain = root.get("abstain").booleanValue();
			if (abstain != assignments.isEmpty()) {
				throw invalid();
			}
			final String reviewNote = nullableText(root.get("review_note"));
			if (reviewNote != null && reviewNote.length() > 500) {
				throw invalid();
			}
			final List<TaggingVocabularyGap> gaps = gaps(root.get("vocabulary_gaps"));
			return new ValidatedTaggingOutput(oracleId, cardId, assignments, abstain, reviewNote, gaps);
		} catch (JacksonException | IllegalArgumentException exception) {
			throw invalid();
		}
	}

	private static List<TaggingAssignment> assignments(JsonNode node, TaggingModelRequest request) {
		if (!node.isArray() || node.size() > 20
				|| request.vocabulary().stream().filter(TaggingVocabularyEntry::active).count() > 30) {
			throw invalid();
		}
		final Set<UUID> allowed = request.vocabulary().stream()
				.filter(TaggingVocabularyEntry::active).map(TaggingVocabularyEntry::id)
				.collect(java.util.stream.Collectors.toSet());
		final Set<UUID> seen = new HashSet<>();
		final List<TaggingAssignment> results = new ArrayList<>();
		int evidenceCharacters = 0;
		for (final JsonNode assignment : node) {
			requireFields(assignment, Set.of("tag_id", "intensity", "confidence", "evidence"));
			final UUID tagId = uuid(assignment.get("tag_id"));
			final String intensity = text(assignment.get("intensity"));
			final String confidence = text(assignment.get("confidence"));
			final String evidence = text(assignment.get("evidence"));
			if (!allowed.contains(tagId) || !seen.add(tagId)
					|| !Set.of("strong", "medium", "weak").contains(intensity)
					|| !Set.of("high", "medium", "low").contains(confidence)
					|| !literalEvidence(evidence, request.faces())) {
				throw invalid();
			}
			evidenceCharacters += evidence.length();
			if (evidenceCharacters > 2_000) {
				throw invalid();
			}
			results.add(new TaggingAssignment(tagId, intensity, confidence, evidence));
		}
		return results;
	}

	private static List<TaggingVocabularyGap> gaps(JsonNode node) {
		if (!node.isArray() || node.size() > 3) {
			throw invalid();
		}
		final List<TaggingVocabularyGap> results = new ArrayList<>();
		for (final JsonNode gap : node) {
			requireFields(gap, Set.of("suggested_key", "explanation"));
			final String key = nullableText(gap.get("suggested_key"));
			final String explanation = text(gap.get("explanation"));
			if ((key != null && (key.length() > 100 || !SLUG.matcher(key).matches()))
					|| explanation.isBlank() || explanation.length() > 200) {
				throw invalid();
			}
			results.add(new TaggingVocabularyGap(key, explanation));
		}
		return results;
	}

	private static boolean literalEvidence(String evidence, List<TaggingModelFace> faces) {
		if (evidence.isBlank()) {
			return false;
		}
		for (final TaggingModelFace face : faces) {
			final String prefix = face.name() + ": ";
			if (evidence.startsWith(prefix)) {
				final String excerpt = evidence.substring(prefix.length());
				if (!excerpt.isBlank() && face.oracleText() != null && face.oracleText().contains(excerpt)) {
					return true;
				}
			}
		}
		return false;
	}

	private static void requireFields(JsonNode node, Set<String> fields) {
		if (node == null || !node.isObject() || node.size() != fields.size()) {
			throw invalid();
		}
		for (final String field : fields) {
			if (!node.has(field)) {
				throw invalid();
			}
		}
	}

	private static String text(JsonNode node) {
		if (!node.isString()) {
			throw invalid();
		}
		return node.stringValue();
	}

	private static String nullableText(JsonNode node) {
		if (node.isNull()) {
			return null;
		}
		return text(node);
	}

	private static UUID uuid(JsonNode node) {
		try {
			return UUID.fromString(text(node));
		} catch (IllegalArgumentException exception) {
			throw invalid();
		}
	}

	private static UUID nullableUuid(JsonNode node) {
		return node.isNull() ? null : uuid(node);
	}

	private static Long nullableLong(JsonNode node) {
		if (node.isNull()) {
			return null;
		}
		if (!node.isIntegralNumber() || !node.canConvertToLong()) {
			throw invalid();
		}
		final long value = node.longValue();
		if (value <= 0) {
			throw invalid();
		}
		return value;
	}

	private static TaggingOutputValidationException invalid() {
		return new TaggingOutputValidationException();
	}
}
