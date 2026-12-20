package com.deckbuilder.mtgdeckbuilder.infrastructure.importer;

import com.deckbuilder.mtgdeckbuilder.model.ScryfallTaggerTag;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Scryfall Tagger bulk reader")
class ScryfallTaggerBulkReaderTest {

	private static final UUID TAG_ID = UUID.fromString("6b5b90c1-bc13-41be-a2e4-0dd80e278a00");
	private static final UUID PARENT_ID = UUID.fromString("8b5b90c1-bc13-41be-a2e4-0dd80e278a00");
	private static final UUID CHILD_ID = UUID.fromString("9b5b90c1-bc13-41be-a2e4-0dd80e278a00");
	private static final UUID ORACLE_ID = UUID.fromString("1b5b90c1-bc13-41be-a2e4-0dd80e278a00");

	private final ScryfallTaggerBulkReader reader = new ScryfallTaggerBulkReader(new ObjectMapper());

	@TempDir
	Path tempDir;

	@Test
	@DisplayName("Should preserve oracle tag hierarchy, aliases, weights and annotations")
	void shouldReadOracleTagsAndEvidence() throws Exception {
		final Path file = write("oracle-tags.json", """
				[{
				  "object":"tag",
				  "id":"%s",
				  "slug":"card-draw",
				  "label":"Card Draw",
				  "uri":"https://tagger.scryfall.com/tags/%s",
				  "type":"oracle",
				  "description":"Draws cards.",
				  "parent_ids":["%s"],
				  "child_ids":["%s"],
				  "aliases":["draw"],
				  "taggings":[{"oracle_id":"%s","weight":"very_strong","annotation":"Primary effect"}]
				}]
				""".formatted(TAG_ID, TAG_ID, PARENT_ID, CHILD_ID, ORACLE_ID));
		final List<ScryfallTaggerTag> tags = new ArrayList<>();

		final ScryfallTaggerBulkReader.ReadResult result = this.reader.read(file, 10, tags::add);

		assertThat(result.tagsRead()).isEqualTo(1);
		assertThat(result.evidenceRead()).isEqualTo(1);
		assertThat(result.errors()).isZero();
		assertThat(tags).singleElement().satisfies(tag -> {
			assertThat(tag.id()).isEqualTo(TAG_ID);
			assertThat(tag.type()).isEqualTo("oracle");
			assertThat(tag.parentIds()).containsExactly(PARENT_ID);
			assertThat(tag.childIds()).containsExactly(CHILD_ID);
			assertThat(tag.aliases()).containsExactly("draw");
			assertThat(tag.taggings()).singleElement().satisfies(evidence -> {
				assertThat(evidence.oracleId()).isEqualTo(ORACLE_ID);
				assertThat(evidence.weight()).isEqualTo("very_strong");
				assertThat(evidence.annotation()).isEqualTo("Primary effect");
			});
		});
	}

	@Test
	@DisplayName("Should reject art tags and collect only the configured number of errors")
	void shouldRejectWrongTagTypeAndBoundErrorMessages() throws Exception {
		final Path file = write("mixed-tags.json", """
				[
				  {"object":"tag","id":"%s","slug":"art","label":"Art","type":"illustration","taggings":[]},
				  {"object":"tag","id":"not-a-uuid","slug":"bad","label":"Bad","type":"oracle","taggings":[]}
				]
				""".formatted(TAG_ID));
		final List<ScryfallTaggerTag> tags = new ArrayList<>();

		final ScryfallTaggerBulkReader.ReadResult result = this.reader.read(file, 1, tags::add);

		assertThat(result.errors()).isEqualTo(2);
		assertThat(result.errorMessages()).hasSize(1);
		assertThat(tags).isEmpty();
	}

	@Test
	@DisplayName("Should fail closed on truncated JSON")
	void shouldRejectTruncatedJson() throws Exception {
		final Path file = write("truncated.json", "[{\"object\":\"tag\"");

		assertThatThrownBy(() -> this.reader.read(file, 10, ignored -> {
		})).isInstanceOf(java.io.IOException.class);
	}

	@Test
	@DisplayName("Should require a root array with no trailing JSON")
	void shouldRejectWrongRootAndTrailingContent() throws Exception {
		final Path objectRoot = write("object-root.json", "{}");
		final Path trailing = write("trailing.json", "[] {}");

		assertThatThrownBy(() -> this.reader.read(objectRoot, 10, ignored -> {
		})).isInstanceOf(java.io.IOException.class).hasMessageContaining("JSON array");
		assertThatThrownBy(() -> this.reader.read(trailing, 10, ignored -> {
		})).isInstanceOf(java.io.IOException.class).hasMessageContaining("Unexpected content");
		assertThatThrownBy(() -> this.reader.read(trailing, -1, ignored -> {
		})).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("maxErrors");
	}

	@Test
	@DisplayName("Should report malformed rows without stopping at the first row")
	void shouldRejectMalformedFieldsAndNestedValues() throws Exception {
		final Path file = write("invalid-rows.json", """
				[
				  null,
				  "not an object",
				  {"object":"card"},
				  {"object":"tag","type":"illustration"},
				  {"object":"tag","type":"oracle","id":"%s","slug":" ","label":"Label",
				   "uri":"uri","taggings":[]},
				  {"object":"tag","type":"oracle","id":"%s","label":"Label",
				   "uri":"uri","taggings":[]},
				  {"object":"tag","type":"oracle","id":"%s","slug":"slug","label":"Label",
				   "uri":"uri"},
				  {"object":"tag","type":"oracle","id":"%s","slug":"slug","label":"Label",
				   "uri":"uri","taggings":{}},
				  {"object":"tag","type":"oracle","id":"%s","slug":"slug","label":"Label",
				   "uri":"uri","taggings":[null]},
				  {"object":"tag","type":"oracle","id":"%s","slug":"slug","label":"Label",
				   "uri":"uri","taggings":[{"weight":"strong"}]},
				  {"object":"tag","type":"oracle","id":"%s","slug":"slug","label":"Label",
				   "uri":"uri","taggings":[{"oracle_id":"%s","weight":"unknown"}]},
				  {"object":"tag","type":"oracle","id":"%s","slug":"slug","label":"Label",
				   "uri":"uri","taggings":[{"oracle_id":"%s","weight":"weak","annotation":3}]},
				  {"object":"tag","type":"oracle","id":"%s","slug":"slug","label":"Label",
				   "uri":"uri","taggings":[],"parent_ids":"not-an-array"},
				  {"object":"tag","type":"oracle","id":"%s","slug":"slug","label":"Label",
				   "uri":"uri","taggings":[],"parent_ids":["bad-uuid"]},
				  {"object":"tag","type":"oracle","id":"%s","slug":"slug","label":"Label",
				   "uri":"uri","taggings":[],"child_ids":[7]},
				  {"object":"tag","type":"oracle","id":"%s","slug":"slug","label":"Label",
				   "uri":"uri","taggings":[],"aliases":[7]}
				  ,
				  {"object":"tag","type":"oracle","id":"%s","slug":"slug","label":"Label",
				   "uri":"uri","taggings":[],"aliases":"not-an-array"}
				]
				""".formatted(
				TAG_ID, TAG_ID, TAG_ID, TAG_ID, TAG_ID, TAG_ID, ORACLE_ID, TAG_ID, ORACLE_ID,
				TAG_ID, TAG_ID, TAG_ID, TAG_ID, TAG_ID, TAG_ID, TAG_ID));
		final List<ScryfallTaggerTag> tags = new ArrayList<>();

		final ScryfallTaggerBulkReader.ReadResult result = this.reader.read(file, 20, tags::add);

		assertThat(result.tagsRead()).isZero();
		assertThat(result.errors()).isEqualTo(17);
		assertThat(result.errorMessages()).hasSize(17);
		assertThat(tags).isEmpty();
	}

	@Test
	@DisplayName("Should accept absent optional metadata and empty arrays")
	void shouldDefaultOptionalMetadata() throws Exception {
		final Path file = write("optional-fields.json", """
				[{"object":"tag","id":"%s","slug":"draw","label":"Draw","uri":"uri",
				  "type":"oracle","description":null,"parent_ids":null,"child_ids":null,
				  "aliases":null,"taggings":[]}]
				""".formatted(TAG_ID));
		final List<ScryfallTaggerTag> tags = new ArrayList<>();

		final ScryfallTaggerBulkReader.ReadResult result = this.reader.read(file, 0, tags::add);

		assertThat(result.tagsRead()).isEqualTo(1);
		assertThat(result.errorMessages()).isEmpty();
		assertThat(tags).singleElement().satisfies(tag -> {
			assertThat(tag.description()).isNull();
			assertThat(tag.parentIds()).isEmpty();
			assertThat(tag.childIds()).isEmpty();
			assertThat(tag.aliases()).isEmpty();
		});
	}

	@Test
	@DisplayName("Should collapse identical duplicate evidence and reject conflicting duplicates")
	void shouldHandleDuplicateEvidenceWithinTag() throws Exception {
		final String base = """
				{"object":"tag","id":"%s","slug":"draw","label":"Draw","uri":"https://example.test",
				 "type":"oracle","taggings":[
				   {"oracle_id":"%s","weight":"strong","annotation":"same"},
				   {"oracle_id":"%s","weight":"strong","annotation":"same"}
				 ]}
				""".formatted(TAG_ID, ORACLE_ID, ORACLE_ID);
		final Path identical = write("duplicate-identical.json", "[" + base + "]");
		final List<ScryfallTaggerTag> tags = new ArrayList<>();

		final ScryfallTaggerBulkReader.ReadResult result = this.reader.read(identical, 10, tags::add);

		assertThat(result.evidenceRead()).isEqualTo(1);
		assertThat(result.duplicateEvidence()).isEqualTo(1);
		assertThat(tags).singleElement().satisfies(tag ->
				assertThat(tag.taggings()).hasSize(1));

		final Path conflicting = write("duplicate-conflicting.json", """
				[{"object":"tag","id":"%s","slug":"draw","label":"Draw","uri":"https://example.test",
				 "type":"oracle","taggings":[
				   {"oracle_id":"%s","weight":"strong","annotation":"first"},
				   {"oracle_id":"%s","weight":"weak","annotation":"different"}
				 ]}]
				""".formatted(TAG_ID, ORACLE_ID, ORACLE_ID));
		final List<ScryfallTaggerTag> conflictingTags = new ArrayList<>();

		final ScryfallTaggerBulkReader.ReadResult conflictingResult =
				this.reader.read(conflicting, 10, conflictingTags::add);

		assertThat(conflictingResult.errors()).isEqualTo(1);
		assertThat(conflictingTags).isEmpty();
	}

	private Path write(String name, String content) throws Exception {
		final Path file = this.tempDir.resolve(name);
		Files.writeString(file, content);
		return file;
	}
}
