package com.deckbuilder.mtgdeckbuilder.application.tagging;

import com.deckbuilder.mtgdeckbuilder.infrastructure.CanonicalCardTagRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.TaggingVocabularySnapshotRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CanonicalCardTagEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.TaggingVocabularySnapshotEntity;
import org.junit.jupiter.api.Test;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TaggingVocabularyServiceTest {
	private final CanonicalCardTagRepository tags = mock(CanonicalCardTagRepository.class);
	private final TaggingVocabularySnapshotRepository snapshots = mock(TaggingVocabularySnapshotRepository.class);
	private final TaggingVocabularyService service = new TaggingVocabularyService(
			this.tags, this.snapshots, new ObjectMapper());

	@Test
	void dryRunBuildsStablePublicActiveSnapshotWithoutPersisting() {
		when(this.tags.findAllByStatusAndVisibilityAndMergedIntoIdIsNullOrderByTagKeyAsc("active", "public"))
				.thenReturn(List.of(tag("active_key", "public"), tag("internal_key", "internal")),
						List.of(tag("active_key", "public")));

		final TaggingVocabularySnapshot first = this.service.current(false);
		final TaggingVocabularySnapshot second = this.service.current(false);

		assertThat(first.version()).isNull();
		assertThat(first.entries()).singleElement().satisfies(entry -> {
			assertThat(entry.key()).isEqualTo("active_key");
			assertThat(entry.active()).isTrue();
		});
		assertThat(first.fingerprint()).hasSize(64).isEqualTo(second.fingerprint());
		verify(this.tags, org.mockito.Mockito.times(2))
				.findAllByStatusAndVisibilityAndMergedIntoIdIsNullOrderByTagKeyAsc("active", "public");
		verify(this.snapshots, never()).save(any());
		verify(this.snapshots, never()).findByFingerprint(any());
	}

	@Test
	void persistentSnapshotReusesSameFingerprintOrCreatesOneWhenMissing() {
		final TaggingVocabularySnapshotEntity existing = new TaggingVocabularySnapshotEntity();
		existing.setVersion(4L);
		existing.setFingerprint("a".repeat(64));
		when(this.tags.findAllByStatusAndVisibilityAndMergedIntoIdIsNullOrderByTagKeyAsc("active", "public"))
				.thenReturn(List.of());
		final String emptyFingerprint = "4f53cda18c2baa0c0354bb5f9a3ecbe5ed12ab4d8e11ba873c2f11161202b945";
		when(this.snapshots.findByFingerprint(emptyFingerprint)).thenReturn(Optional.of(existing));

		final TaggingVocabularySnapshot reused = this.service.current(true);

		assertThat(reused.version()).isEqualTo(4L);
		assertThat(reused.entries()).isEmpty();
		verify(this.snapshots, never()).save(any());

		when(this.snapshots.findByFingerprint(emptyFingerprint)).thenReturn(Optional.empty());
		when(this.snapshots.save(any(TaggingVocabularySnapshotEntity.class))).thenAnswer(invocation -> {
			final TaggingVocabularySnapshotEntity created = invocation.getArgument(0);
			created.setVersion(5L);
			return created;
		});
		final TaggingVocabularySnapshot created = this.service.current(true);

		assertThat(created.version()).isEqualTo(5L);
		verify(this.snapshots).save(any(TaggingVocabularySnapshotEntity.class));
	}

	@Test
	void rejectsVocabularyAbovePlaybookLimit() {
		when(this.tags.findAllByStatusAndVisibilityAndMergedIntoIdIsNullOrderByTagKeyAsc("active", "public"))
				.thenReturn(java.util.stream.IntStream.range(0, 31)
						.mapToObj(index -> tag("tag_" + index, "public")).toList());

		assertThatThrownBy(() -> this.service.current(false))
				.isInstanceOf(IllegalStateException.class)
				.hasMessage("TAGGING_VOCABULARY_LIMIT_EXCEEDED");
	}

	@Test
	void reportsSnapshotSerializationFailureClearly() throws Exception {
		final ObjectMapper mapper = mock(ObjectMapper.class);
		when(this.tags.findAllByStatusAndVisibilityAndMergedIntoIdIsNullOrderByTagKeyAsc("active", "public"))
				.thenReturn(List.of());
		when(mapper.writeValueAsString(any())).thenThrow(mock(JacksonException.class));

		assertThatThrownBy(() -> new TaggingVocabularyService(this.tags, this.snapshots, mapper).current(false))
				.isInstanceOf(IllegalStateException.class)
				.hasMessage("TAGGING_VOCABULARY_SNAPSHOT_FAILED");
	}

	private static CanonicalCardTagEntity tag(String key, String visibility) {
		final CanonicalCardTagEntity entity = new CanonicalCardTagEntity();
		entity.setId(UUID.nameUUIDFromBytes(key.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
		entity.setTagKey(key);
		entity.setFamily("effect");
		entity.setLabel(key);
		entity.setDefinition("Definition.");
		entity.setStatus("active");
		entity.setVisibility(visibility);
		return entity;
	}
}
