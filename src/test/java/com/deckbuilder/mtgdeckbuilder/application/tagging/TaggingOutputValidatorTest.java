package com.deckbuilder.mtgdeckbuilder.application.tagging;

import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingModelFace;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingModelRequest;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingVocabularyEntry;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingPlaybook;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TaggingOutputValidatorTest {
	private static final UUID ORACLE_ID = UUID.fromString("123e4567-e89b-12d3-a456-426614174000");
	private static final UUID TAG_ID = UUID.fromString("123e4567-e89b-12d3-a456-426614174001");
	private final TaggingOutputValidator validator = new TaggingOutputValidator();
	private final TaggingModelRequest request = new TaggingModelRequest(
			"0.2", ORACLE_ID, null,
			List.of(new TaggingModelFace(0, "Front", "Create a Treasure token.", "Sorcery"),
					new TaggingModelFace(1, "Back", "Draw a card.", "Creature")),
			List.of("transform"), "transform",
			List.of(new TaggingVocabularyEntry(TAG_ID, "create_treasure_tokens", "effect",
					"Create Treasure tokens", "Creates one or more Treasure tokens.", true)));

	@Test
	void acceptsOutputOnlyWhenIdentityVocabularyAndEvidenceMatchRequest() {
		final var output = this.validator.validate("""
				{
				  "playbook_version": "0.2",
				  "card_identity": {"oracle_id": "%s", "card_id": null},
				  "assignments": [{
				    "tag_id": "%s", "intensity": "medium", "confidence": "high",
				    "evidence": "Front: Create a Treasure token."
				  }],
				  "abstain": false,
				  "review_note": null,
				  "vocabulary_gaps": []
				}
				""".formatted(ORACLE_ID, TAG_ID), this.request);

		assertThat(output.assignments()).hasSize(1);
		assertThat(output.assignments().getFirst().evidence()).isEqualTo("Front: Create a Treasure token.");
	}

	@Test
	void rejectsUnknownFieldsAndInvalidIdentityWithoutEchoingModelPayload() {
		final String output = """
				{"playbook_version":"0.2","card_identity":{"oracle_id":"%s","card_id":null},
				 "assignments":[],"abstain":true,"review_note":null,"vocabulary_gaps":[],
				 "secret":"never persist this"}
				""".formatted(ORACLE_ID);

		assertThatThrownBy(() -> this.validator.validate(output, this.request))
				.isInstanceOf(TaggingOutputValidationException.class)
				.hasMessageNotContaining("never persist this");
	}

	@Test
	void rejectsContradictoryAbstentionAndNonLiteralEvidence() {
		final String evidenceMismatch = """
				{"playbook_version":"0.2","card_identity":{"oracle_id":"%s","card_id":null},
				 "assignments":[{"tag_id":"%s","intensity":"strong","confidence":"high",
				 "evidence":"The card accelerates mana."}],
				 "abstain":false,"review_note":null,"vocabulary_gaps":[]}
				""".formatted(ORACLE_ID, TAG_ID);
		final String abstainWithAssignment = evidenceMismatch
				.replace("\"abstain\":false", "\"abstain\":true");

		assertThatThrownBy(() -> this.validator.validate(evidenceMismatch, this.request))
				.isInstanceOf(TaggingOutputValidationException.class);
		assertThatThrownBy(() -> this.validator.validate(abstainWithAssignment, this.request))
				.isInstanceOf(TaggingOutputValidationException.class);
	}

	@Test
	void rejectsMalformedTrailingDuplicateAndOversizedJsonWithoutExposingPayload() {
		assertInvalid("{");
		assertInvalid(validOutput().replace("\"abstain\":true", "\"abstain\":true,\"abstain\":true"));
		assertInvalid(validOutput() + " {}");
		assertInvalid("x".repeat(16_385));
	}

	@Test
	void rejectsMismatchedIdentityUnknownInactiveDuplicateTagsAndInvalidEnums() {
		assertInvalid(validOutput().replace(ORACLE_ID.toString(), UUID.randomUUID().toString()));
		assertInvalid(validOutputWithAssignment().replace(TAG_ID.toString(), UUID.randomUUID().toString()));
		final TaggingModelRequest inactiveRequest = new TaggingModelRequest(TaggingPlaybook.VERSION, ORACLE_ID, null,
				this.request.faces(), this.request.keywords(), this.request.layout(),
				List.of(new TaggingVocabularyEntry(TAG_ID, "treasure", "effect", "Treasure",
						"Creates Treasure.", false)));
		assertThatThrownBy(() -> this.validator.validate(validOutputWithAssignment(), inactiveRequest))
				.isInstanceOf(TaggingOutputValidationException.class);
		assertInvalid(validOutputWithAssignment().replace("\"intensity\":\"medium\"", "\"intensity\":\"extreme\""));
		assertInvalid(validOutputWithAssignment().replace("\"confidence\":\"high\"", "\"confidence\":\"certain\""));
		final String assignment = """
				{"tag_id":"%s","intensity":"medium","confidence":"high",
				 "evidence":"Front: Create a Treasure token."}
				""".formatted(TAG_ID);
		assertInvalid(output("[" + assignment + "," + assignment + "]", false, "null", "[]"));
	}

	@Test
	void enforcesAssignmentEvidenceNoteVocabularyAndGapLimits() {
		final String assignment = """
				{"tag_id":"%s","intensity":"medium","confidence":"high",
				 "evidence":"Front: Create a Treasure token."}
				""".formatted(TAG_ID);
		assertInvalid(output("[]", false, "null", "[]"));
		assertInvalid(output("[" + assignment + "]", true, "null", "[]"));
		assertInvalid(output("[" + java.util.Collections.nCopies(21, assignment)
				.stream().collect(java.util.stream.Collectors.joining(",")) + "]", false, "null", "[]"));
		final TaggingModelRequest longTextRequest = new TaggingModelRequest(TaggingPlaybook.VERSION,
				ORACLE_ID, null, List.of(new TaggingModelFace(0, "Front", "x".repeat(2_100), "Sorcery")),
				List.of(), "normal", this.request.vocabulary());
		final String longEvidence = assignment.replace(
				"Front: Create a Treasure token.", "Front: " + "x".repeat(2_000));
		assertThatThrownBy(() -> this.validator.validate(
				output("[" + longEvidence + "]", false, "null", "[]"), longTextRequest))
				.isInstanceOf(TaggingOutputValidationException.class);
		assertInvalid(output("[" + assignment + "]", false, "\"" + "n".repeat(501) + "\"", "[]"));
		final List<TaggingVocabularyEntry> tooManyTags = java.util.stream.IntStream.range(0, 31)
				.mapToObj(index -> new TaggingVocabularyEntry(UUID.randomUUID(), "tag-" + index, "effect",
						"Tag", "Definition", true)).toList();
		final TaggingModelRequest oversizedVocabulary = new TaggingModelRequest(
				TaggingPlaybook.VERSION, ORACLE_ID, null, this.request.faces(), List.of(), "normal", tooManyTags);
		assertThatThrownBy(() -> this.validator.validate(abstention(), oversizedVocabulary))
				.isInstanceOf(TaggingOutputValidationException.class);
		assertInvalid(output("[ " + assignment + " ]", false, "null", "["
				+ gap("bad_key", "explanation") + "]"));
		assertInvalid(output("[ " + assignment + " ]", false, "null", "["
				+ gap("a".repeat(101), "explanation") + "]"));
		assertInvalid(output("[ " + assignment + " ]", false, "null", "["
				+ gap("good-key", " ") + "]"));
		assertInvalid(output("[ " + assignment + " ]", false, "null", "["
				+ gap("good-key", "x".repeat(201)) + "]"));
		assertInvalid(output("[ " + assignment + " ]", false, "null", "["
				+ gap("one", "reason") + "," + gap("two", "reason") + ","
				+ gap("three", "reason") + "," + gap("four", "reason") + "]"));
	}

	@Test
	void acceptsFallbackIdentityAndMaximumAssignmentAndGapCounts() {
		final List<TaggingVocabularyEntry> entries = java.util.stream.IntStream.range(0, 20)
				.mapToObj(index -> new TaggingVocabularyEntry(UUID.randomUUID(), "tag-" + index, "effect",
						"Tag", "Definition", true)).toList();
		final TaggingModelRequest request = new TaggingModelRequest(TaggingPlaybook.VERSION, null, 42L,
				List.of(new TaggingModelFace(0, "Front", "x".repeat(2_000), "Sorcery")),
				List.of(), "normal", entries);
		final String assignments = entries.stream().map(entry -> """
				{"tag_id":"%s","intensity":"weak","confidence":"low","evidence":"Front: %s"}
				""".formatted(entry.id(), "x".repeat(90))).collect(java.util.stream.Collectors.joining(","));
		final String gaps = "[" + gap("gap-one", "reason") + "," + gap("gap-two", "reason")
				+ "," + gap(null, "reason") + "]";
		final String result = """
				{"playbook_version":"0.2","card_identity":{"oracle_id":null,"card_id":42},
				 "assignments":[%s],"abstain":false,"review_note":"%s","vocabulary_gaps":%s}
				""".formatted(assignments, "n".repeat(500), gaps);

		assertThat(this.validator.validate(result, request).assignments()).hasSize(20);
		final String overEvidenceLimit = entries.stream().map(entry -> """
				{"tag_id":"%s","intensity":"weak","confidence":"low","evidence":"Front: %s"}
				""".formatted(entry.id(), "x".repeat(100))).collect(java.util.stream.Collectors.joining(","));
		assertThatThrownBy(() -> this.validator.validate("""
				{"playbook_version":"0.2","card_identity":{"oracle_id":null,"card_id":42},
				 "assignments":[%s],"abstain":false,"review_note":null,"vocabulary_gaps":[]}
				""".formatted(overEvidenceLimit), request))
				.isInstanceOf(TaggingOutputValidationException.class);
	}

	@Test
	void rejectsMalformedTypesMissingFieldsAndNonpositiveOrOverflowFallbackIds() {
		assertThatThrownBy(() -> this.validator.validate(null, this.request))
				.isInstanceOf(TaggingOutputValidationException.class);
		assertThatThrownBy(() -> this.validator.validate(abstention() + " {}", this.request))
				.isInstanceOf(TaggingOutputValidationException.class);
		assertThatThrownBy(() -> this.validator.validate(abstention(), null))
				.isInstanceOf(TaggingOutputValidationException.class);
		assertInvalid(abstention().replace("\"review_note\":null,", ""));
		assertInvalid(abstention().replace("\"review_note\":null", "\"unknown_field\":null"));
		assertInvalid(abstention().replace("\"playbook_version\":\"0.2\"", "\"playbook_version\":2"));
		assertInvalid(abstention().replace("\"playbook_version\":\"0.2\"", "\"playbook_version\":\"0.1\""));
		assertInvalid(abstention().replace("\"abstain\":true", "\"abstain\":\"true\""));
		assertInvalid(abstention().replace(ORACLE_ID.toString(), "not-a-uuid"));
		assertInvalid(abstention().replace("\"card_identity\":{\"oracle_id\":\"" + ORACLE_ID
				+ "\",\"card_id\":null}", "\"card_identity\":null"));
		assertInvalid(abstention().replace("\"card_identity\":{\"oracle_id\":\"" + ORACLE_ID
				+ "\",\"card_id\":null}", "\"card_identity\":\"invalid\""));

		final String validFallback = """
				{"playbook_version":"0.2","card_identity":{"oracle_id":null,"card_id":42},
				 "assignments":[],"abstain":true,"review_note":null,"vocabulary_gaps":[]}
				""";
		final TaggingModelRequest fallbackRequest = new TaggingModelRequest(
				TaggingPlaybook.VERSION, null, 42L, this.request.faces(), List.of(), "normal", this.request.vocabulary());
		assertThat(this.validator.validate(validFallback, fallbackRequest).cardId()).isEqualTo(42L);
		assertThatThrownBy(() -> this.validator.validate(
				validFallback.replace("\"card_id\":42", "\"card_id\":43"), fallbackRequest))
				.isInstanceOf(TaggingOutputValidationException.class);
		assertThatThrownBy(() -> this.validator.validate(
				validFallback.replace("\"card_id\":42", "\"card_id\":\"42\""), fallbackRequest))
				.isInstanceOf(TaggingOutputValidationException.class);
		assertThatThrownBy(() -> this.validator.validate(
				validFallback.replace("\"card_id\":42", "\"card_id\":0"), fallbackRequest))
				.isInstanceOf(TaggingOutputValidationException.class);
		assertThatThrownBy(() -> this.validator.validate(
				validFallback.replace("\"card_id\":42", "\"card_id\":9223372036854775808"), fallbackRequest))
				.isInstanceOf(TaggingOutputValidationException.class);
	}

	@Test
	void acceptsLiteralEvidenceFromLaterFaceAndRejectsBlankEvidenceAndMalformedGapTypes() {
		final String secondFaceEvidence = validOutputWithAssignment()
				.replace("Front: Create a Treasure token.", "Back: Draw a card.");
		assertThat(this.validator.validate(secondFaceEvidence, this.request).assignments()).hasSize(1);
		assertInvalid(validOutputWithAssignment().replace(
				"Front: Create a Treasure token.", "Front: "));
		assertInvalid(abstention().replace("\"vocabulary_gaps\":[]", "\"vocabulary_gaps\":{}"));
		assertInvalid(abstention().replace("\"review_note\":null", "\"review_note\":true"));
		assertInvalid(validOutputWithAssignment().replace("\"assignments\":[", "\"assignments\":{"));
		assertInvalid(validOutputWithAssignment().replace(TAG_ID.toString(), "not-a-uuid"));
		assertInvalid(validOutputWithAssignment().replace(
				"Front: Create a Treasure token.", " "));
		final TaggingModelRequest noOracleText = new TaggingModelRequest(
				TaggingPlaybook.VERSION, ORACLE_ID, null,
				List.of(new TaggingModelFace(0, "Front", null, "Sorcery")),
				List.of(), "normal", this.request.vocabulary());
		assertThatThrownBy(() -> this.validator.validate(validOutputWithAssignment(), noOracleText))
				.isInstanceOf(TaggingOutputValidationException.class);
	}

	private String validOutput() {
		return abstention();
	}

	private String validOutputWithAssignment() {
		return output("""
				[{"tag_id":"%s","intensity":"medium","confidence":"high",
				  "evidence":"Front: Create a Treasure token."}]
				""".formatted(TAG_ID), false, "null", "[]");
	}

	private static String abstention() {
		return output("[]", true, "null", "[]");
	}

	private static String output(String assignments, boolean abstain, String reviewNote, String gaps) {
		return """
				{"playbook_version":"0.2","card_identity":{"oracle_id":"%s","card_id":null},
				 "assignments":%s,"abstain":%s,"review_note":%s,"vocabulary_gaps":%s}
				""".formatted(ORACLE_ID, assignments, abstain, reviewNote, gaps);
	}

	private static String gap(String key, String explanation) {
		return """
				{"suggested_key":%s,"explanation":"%s"}
				""".formatted(key == null ? "null" : "\"" + key + "\"", explanation);
	}

	private void assertInvalid(String value) {
		assertThatThrownBy(() -> this.validator.validate(value, this.request))
				.isInstanceOf(TaggingOutputValidationException.class)
				.hasMessageNotContaining("secret");
	}
}
