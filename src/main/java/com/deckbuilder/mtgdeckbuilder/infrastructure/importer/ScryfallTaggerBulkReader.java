package com.deckbuilder.mtgdeckbuilder.infrastructure.importer;

import com.deckbuilder.mtgdeckbuilder.model.ScryfallTaggerEvidence;
import com.deckbuilder.mtgdeckbuilder.model.ScryfallTaggerTag;
import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Streams Scryfall's oracle-tags JSON array one tag object at a time.
 */
@Component
public class ScryfallTaggerBulkReader {

	private static final List<String> WEIGHTS = List.of("very_strong", "strong", "median", "weak");

	private final ObjectMapper objectMapper;

	public ScryfallTaggerBulkReader(ObjectMapper objectMapper) {
		this.objectMapper = objectMapper;
	}

	public ReadResult read(Path file, int maxErrors, Consumer<ScryfallTaggerTag> onTag) throws IOException {
		if (maxErrors < 0) {
			throw new IllegalArgumentException("maxErrors must not be negative");
		}
		int tagsRead = 0;
		int evidenceRead = 0;
		int duplicateEvidence = 0;
		int errors = 0;
		int index = 0;
		final List<String> errorMessages = new ArrayList<>(Math.min(maxErrors, 100));

		try (JsonParser parser = this.objectMapper.createParser(file)) {
			try {
				if (parser.nextToken() != JsonToken.START_ARRAY) {
					throw new IOException("Tagger bulk must be a JSON array");
				}
				JsonToken token;
				while ((token = parser.nextToken()) != JsonToken.END_ARRAY) {
					if (token == null) {
						throw new IOException("Tagger bulk ended before the JSON array was complete");
					}
					index++;
					final JsonNode node = parser.readValueAsTree();
					final ParsedTag parsed;
					try {
						parsed = toTag(node);
					}
					catch (IllegalArgumentException ex) {
						errors++;
						if (errorMessages.size() < maxErrors) {
							errorMessages.add("Tag " + index + ": " + ex.getMessage());
						}
						continue;
					}
					onTag.accept(parsed.tag());
					tagsRead++;
					evidenceRead += parsed.tag().taggings().size();
					duplicateEvidence += parsed.duplicateEvidence();
				}
				if (parser.nextToken() != null) {
					throw new IOException("Unexpected content after Tagger JSON array");
				}
			}
			catch (JacksonException exception) {
				throw new IOException("Invalid Tagger JSON", exception);
			}
		}
		return new ReadResult(tagsRead, evidenceRead, duplicateEvidence, errors, List.copyOf(errorMessages));
	}

	private static ParsedTag toTag(JsonNode node) {
		if (node == null || !node.isObject()) {
			throw new IllegalArgumentException("tag must be an object");
		}
		if (!"tag".equals(text(node, "object"))) {
			throw new IllegalArgumentException("object must be 'tag'");
		}
		final String type = text(node, "type");
		if (!"oracle".equals(type)) {
			throw new IllegalArgumentException("type must be 'oracle'");
		}
		final UUID id = uuid(node, "id");
		final String slug = requiredText(node, "slug");
		final String label = requiredText(node, "label");
		final String uri = requiredText(node, "uri");
		final JsonNode taggingsNode = node.get("taggings");
		if (taggingsNode == null || !taggingsNode.isArray()) {
			throw new IllegalArgumentException("taggings must be an array");
		}
		final Map<UUID, ScryfallTaggerEvidence> taggingsByOracleId = new LinkedHashMap<>();
		int duplicateEvidence = 0;
		for (final JsonNode tagging : taggingsNode) {
			if (!tagging.isObject()) {
				throw new IllegalArgumentException("tagging must be an object");
			}
			final UUID oracleId = uuid(tagging, "oracle_id");
			final String weight = requiredText(tagging, "weight");
			if (!WEIGHTS.contains(weight)) {
				throw new IllegalArgumentException("unsupported weight");
			}
			final ScryfallTaggerEvidence evidence =
					new ScryfallTaggerEvidence(oracleId, weight, nullableText(tagging, "annotation"));
			final ScryfallTaggerEvidence previous = taggingsByOracleId.putIfAbsent(oracleId, evidence);
			if (previous != null) {
				if (!previous.equals(evidence)) {
					throw new IllegalArgumentException("conflicting duplicate evidence for oracle_id");
				}
				duplicateEvidence++;
			}
		}
		final ScryfallTaggerTag tag = new ScryfallTaggerTag(
				id,
				slug,
				label,
				uri,
				type,
				nullableText(node, "description"),
				uuidArray(node, "parent_ids"),
				uuidArray(node, "child_ids"),
				textArray(node, "aliases"),
				List.copyOf(taggingsByOracleId.values()));
		return new ParsedTag(tag, duplicateEvidence);
	}

	private static String requiredText(JsonNode node, String field) {
		final String value = text(node, field);
		if (value == null || value.isBlank()) {
			throw new IllegalArgumentException(field + " is required");
		}
		return value;
	}

	private static String nullableText(JsonNode node, String field) {
		final JsonNode value = node.get(field);
		if (value == null || value.isNull()) {
			return null;
		}
		if (!value.isTextual()) {
			throw new IllegalArgumentException(field + " must be a string or null");
		}
		return value.textValue();
	}

	private static String text(JsonNode node, String field) {
		final JsonNode value = node.get(field);
		return value != null && value.isTextual() ? value.textValue() : null;
	}

	private static UUID uuid(JsonNode node, String field) {
		final String value = text(node, field);
		try {
			if (value == null) {
				throw new IllegalArgumentException(field + " is required");
			}
			return UUID.fromString(value);
		}
		catch (IllegalArgumentException ex) {
			throw new IllegalArgumentException(field + " must be a UUID");
		}
	}

	private static List<UUID> uuidArray(JsonNode node, String field) {
		final JsonNode value = node.get(field);
		if (value == null || value.isNull()) {
			return List.of();
		}
		if (!value.isArray()) {
			throw new IllegalArgumentException(field + " must be an array or null");
		}
		final List<UUID> values = new ArrayList<>(value.size());
		for (final JsonNode item : value) {
			if (!item.isTextual()) {
				throw new IllegalArgumentException(field + " entries must be UUIDs");
			}
			try {
				values.add(UUID.fromString(item.textValue()));
			}
			catch (IllegalArgumentException ex) {
				throw new IllegalArgumentException(field + " entries must be UUIDs");
			}
		}
		return List.copyOf(values);
	}

	private static List<String> textArray(JsonNode node, String field) {
		final JsonNode value = node.get(field);
		if (value == null || value.isNull()) {
			return List.of();
		}
		if (!value.isArray()) {
			throw new IllegalArgumentException(field + " must be an array or null");
		}
		final List<String> values = new ArrayList<>(value.size());
		for (final JsonNode item : value) {
			if (!item.isTextual()) {
				throw new IllegalArgumentException(field + " entries must be strings");
			}
			values.add(item.textValue());
		}
		return List.copyOf(values);
	}

	private record ParsedTag(ScryfallTaggerTag tag, int duplicateEvidence) {
	}

	public record ReadResult(int tagsRead, int evidenceRead, int duplicateEvidence, int errors,
			List<String> errorMessages) {
	}
}
