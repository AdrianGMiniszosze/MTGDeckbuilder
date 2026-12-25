package com.deckbuilder.mtgdeckbuilder.application.tagging;

import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingModelFace;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingVocabularyEntry;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TaggingRequestBuilderTest {
	@Test
	void sendsOnlyActiveVocabularyAndOracleTextAcrossAllOrderedFaces() throws Exception {
		final UUID activeId = UUID.randomUUID();
		final var request = new TaggingRequestBuilder().build(
				UUID.randomUUID(), null, "transform",
				List.of(new TaggingModelFace(1, "Back", "Draw a card.", "Creature"),
						new TaggingModelFace(0, "Front", "Create a Treasure.", "Sorcery")),
				List.of("transform"),
				List.of(new TaggingVocabularyEntry(activeId, "treasure", "effect", "Treasure",
								"Creates Treasure.", true),
						new TaggingVocabularyEntry(UUID.randomUUID(), "inactive", "effect", "Inactive",
								"Not approved.", false)));
		final String json = new ObjectMapper().writeValueAsString(request);

		assertThat(request.faces()).extracting(TaggingModelFace::name).containsExactly("Front", "Back");
		assertThat(request.vocabulary()).extracting(TaggingVocabularyEntry::id).containsExactly(activeId);
		assertThat(json).contains("oracleText", "keywords", "layout", "vocabulary")
				.doesNotContain("manaCost", "price", "userId", "inactive");
	}

	@Test
	void rejectsOversizedOrDuplicateActiveVocabularyAndKeepsInactiveDuplicateOut() {
		final UUID duplicateId = UUID.randomUUID();
		final TaggingRequestBuilder builder = new TaggingRequestBuilder();
		final var request = builder.build(UUID.randomUUID(), null, "normal",
				List.of(new TaggingModelFace(0, "Front", "Text.", "Sorcery")), List.of(),
				List.of(new TaggingVocabularyEntry(duplicateId, "one", "effect", "One", "Definition.", true),
						new TaggingVocabularyEntry(duplicateId, "inactive", "effect", "Inactive",
								"Not approved.", false)));
		assertThat(request.vocabulary()).hasSize(1);

		assertThatThrownBy(() -> builder.build(UUID.randomUUID(), null, "normal",
				List.of(new TaggingModelFace(0, "Front", "Text.", "Sorcery")), List.of(),
				List.of(new TaggingVocabularyEntry(duplicateId, "one", "effect", "One", "Definition.", true),
						new TaggingVocabularyEntry(duplicateId, "two", "effect", "Two", "Definition.", true))))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> builder.build(UUID.randomUUID(), null, "normal",
				List.of(new TaggingModelFace(0, "Front", "Text.", "Sorcery")), List.of(),
				java.util.stream.IntStream.range(0, 31)
						.mapToObj(index -> new TaggingVocabularyEntry(UUID.randomUUID(), "tag-" + index,
								"effect", "Tag", "Definition.", true)).toList()))
				.isInstanceOf(IllegalArgumentException.class);
	}
}
