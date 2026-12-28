package com.deckbuilder.mtgdeckbuilder.application.tagging;

import com.deckbuilder.mtgdeckbuilder.infrastructure.TaggingVocabularySnapshotRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CanonicalCardTagRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CanonicalCardTagEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.TaggingVocabularySnapshotEntity;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingVocabularyEntry;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.List;

@Service
public class TaggingVocabularyService implements TaggingVocabularyReader {
	private final CanonicalCardTagRepository tagRepository;
	private final TaggingVocabularySnapshotRepository snapshotRepository;
	private final ObjectMapper objectMapper;

	public TaggingVocabularyService(CanonicalCardTagRepository tagRepository,
			TaggingVocabularySnapshotRepository snapshotRepository, ObjectMapper objectMapper) {
		this.tagRepository = tagRepository;
		this.snapshotRepository = snapshotRepository;
		this.objectMapper = objectMapper;
	}

	@Override
	@Transactional
	public TaggingVocabularySnapshot current(boolean persist) {
		final List<TaggingVocabularyEntry> entries = this.tagRepository
				.findAllByStatusAndVisibilityAndMergedIntoIdIsNullOrderByTagKeyAsc("active", "public")
				.stream().filter(tag -> "public".equals(tag.getVisibility()))
				.map(TaggingVocabularyService::entry).toList();
		if (entries.size() > 30) {
			throw new IllegalStateException("TAGGING_VOCABULARY_LIMIT_EXCEEDED");
		}
		try {
			final String snapshotJson = this.objectMapper.writeValueAsString(entries);
			final String fingerprint = sha256(snapshotJson);
			if (!persist) {
				return new TaggingVocabularySnapshot(null, fingerprint, entries);
			}
			final TaggingVocabularySnapshotEntity snapshot = this.snapshotRepository.findByFingerprint(fingerprint)
					.orElse(null);
			final TaggingVocabularySnapshotEntity resolved;
			if (snapshot != null) {
				resolved = snapshot;
			} else {
				final TaggingVocabularySnapshotEntity created = new TaggingVocabularySnapshotEntity();
				created.setFingerprint(fingerprint);
				created.setSnapshot(this.objectMapper.readTree(snapshotJson));
				created.setCreatedAt(OffsetDateTime.now());
				resolved = this.snapshotRepository.save(created);
			}
			return new TaggingVocabularySnapshot(resolved.getVersion(), fingerprint, entries);
		} catch (tools.jackson.core.JacksonException exception) {
			throw new IllegalStateException("TAGGING_VOCABULARY_SNAPSHOT_FAILED");
		}
	}

	private static TaggingVocabularyEntry entry(CanonicalCardTagEntity tag) {
		return new TaggingVocabularyEntry(tag.getId(), tag.getTagKey(), tag.getFamily(),
				tag.getLabel(), tag.getDefinition(), true);
	}

	private static String sha256(String value) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
					.digest(value.getBytes(StandardCharsets.UTF_8)));
		} catch (NoSuchAlgorithmException exception) {
			throw new IllegalStateException(exception);
		}
	}
}
