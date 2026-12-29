package com.deckbuilder.mtgdeckbuilder.application.tagging;

import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingModelFace;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingModelRequest;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingModelResponse;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingVocabularyEntry;
import com.deckbuilder.mtgdeckbuilder.model.tagging.ValidatedTaggingOutput;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class StubTaggingModelClientTest {
	private static final UUID ORACLE_ID = UUID.fromString("123e4567-e89b-12d3-a456-426614174000");
	private static final UUID TAG_ID = UUID.fromString("123e4567-e89b-12d3-a456-426614174001");
	private final ObjectMapper objectMapper = new ObjectMapper();
	private final StubTaggingModelClient client = new StubTaggingModelClient();
	private final TaggingOutputValidator validator = new TaggingOutputValidator();

	@Test
	void returnsDeterministicValidOutputForTheFirstUsableFaceAndActiveTag() {
		final TaggingModelRequest request = request(List.of(
				new TaggingModelFace(0, "Front", "Create a Treasure token.", "Sorcery")),
				List.of(new TaggingVocabularyEntry(TAG_ID, "create_treasure_tokens", "effect",
						"Create Treasure tokens", "Creates one or more Treasure tokens.", true)));

		final TaggingModelResponse first = this.client.generate(request);
		final TaggingModelResponse second = this.client.generate(request);

		assertThat(this.client.provider()).isEqualTo("stub");
		assertThat(this.client.model()).isEqualTo("stub");
		assertThat(first.content()).isEqualTo(second.content());
		assertThat(first.inputTokens()).isNull();
		assertThat(first.outputTokens()).isNull();
		assertThat(first.estimatedCost()).isNull();
		final ValidatedTaggingOutput output = this.validator.validate(first.content(), request);
		assertThat(output.abstain()).isFalse();
		assertThat(output.assignments()).hasSize(1);
		assertThat(output.assignments().getFirst().tagId()).isEqualTo(TAG_ID);
		assertThat(output.assignments().getFirst().evidence()).isEqualTo("Front: Create a Treasure token.");
		assertThat(output.reviewNote()).isNull();
		assertThat(output.vocabularyGaps()).isEmpty();
	}

	@Test
	void truncatesLongEvidenceDeterministicallyAndSupportsFallbackCardIdentity() {
		final String longText = "  " + "x".repeat(250) + "  ";
		final TaggingModelRequest request = new TaggingModelRequest("0.2", null, 42L,
				List.of(new TaggingModelFace(0, "Front", longText, "Sorcery")), List.of(), "normal",
				List.of(new TaggingVocabularyEntry(TAG_ID, "create_treasure_tokens", "effect",
						"Create Treasure tokens", "Creates Treasure tokens.", true)));

		final TaggingModelResponse response = this.client.generate(request);
		final ValidatedTaggingOutput output = this.validator.validate(response.content(), request);
		final JsonNode json = this.objectMapper.readTree(response.content());

		assertThat(output.assignments().getFirst().evidence()).isEqualTo("Front: " + "x".repeat(200));
		assertThat(json.get("card_identity").get("oracle_id").isNull()).isTrue();
		assertThat(json.get("card_identity").get("card_id").asLong()).isEqualTo(42L);
	}

	@Test
	void abstainsWhenNoActiveTagOrUsableFaceExistsAndSkipsInvalidInputs() {
		final TaggingModelRequest noUsableTag = request(
				List.of(new TaggingModelFace(0, "Front", "Draw a card.", "Sorcery")),
				List.of(new TaggingVocabularyEntry(TAG_ID, "internal", "condition", "Internal",
								"Ignored", false),
						new TaggingVocabularyEntry(null, "invalid", "effect", "Invalid",
								"Ignored", true)));
		final TaggingModelResponse noTagResponse = this.client.generate(noUsableTag);
		assertThat(this.objectMapper.readTree(noTagResponse.content()).get("abstain").booleanValue()).isTrue();
		assertThat(this.validator.validate(noTagResponse.content(), noUsableTag).assignments()).isEmpty();

		final TaggingModelRequest noUsableFace = request(
				List.of(new TaggingModelFace(0, null, "Draw a card.", "Sorcery"),
						new TaggingModelFace(1, "Back", null, "Creature"),
						new TaggingModelFace(2, "Back", "   ", "Creature")),
				List.of(new TaggingVocabularyEntry(TAG_ID, "draw_cards", "effect",
						"Draw cards", "Draws cards.", true)));
		final TaggingModelResponse noFaceResponse = this.client.generate(noUsableFace);
		assertThat(this.objectMapper.readTree(noFaceResponse.content()).get("abstain").booleanValue()).isTrue();
		assertThat(this.validator.validate(noFaceResponse.content(), noUsableFace).assignments()).isEmpty();

		final TaggingModelRequest emptyFaceList = request(List.of(),
				List.of(new TaggingVocabularyEntry(TAG_ID, "draw_cards", "effect",
						"Draw cards", "Draws cards.", true)));
		final TaggingModelResponse noFaces = this.client.generate(emptyFaceList);
		final JsonNode noFacesJson = this.objectMapper.readTree(noFaces.content());
		assertThat(noFacesJson.get("abstain").booleanValue()).isTrue();
		assertThat(noFacesJson.get("assignments").size()).isZero();
	}

	private static TaggingModelRequest request(List<TaggingModelFace> faces,
			List<TaggingVocabularyEntry> vocabulary) {
		return new TaggingModelRequest("0.2", ORACLE_ID, null, faces, List.of(), "normal", vocabulary);
	}
}
