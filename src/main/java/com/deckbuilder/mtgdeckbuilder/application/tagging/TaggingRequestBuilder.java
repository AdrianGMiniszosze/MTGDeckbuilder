package com.deckbuilder.mtgdeckbuilder.application.tagging;

import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingModelFace;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingModelRequest;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingPlaybook;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingVocabularyEntry;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

@Component
public class TaggingRequestBuilder {
	public TaggingModelRequest build(
			UUID oracleId,
			Long fallbackCardId,
			String layout,
			List<TaggingModelFace> faces,
			List<String> keywords,
			List<TaggingVocabularyEntry> vocabulary) {
		final List<TaggingVocabularyEntry> activeVocabulary = vocabulary.stream()
				.filter(TaggingVocabularyEntry::active).toList();
		if (activeVocabulary.size() > 30
				|| new HashSet<>(activeVocabulary.stream().map(TaggingVocabularyEntry::id).toList()).size()
						!= activeVocabulary.size()) {
			throw new IllegalArgumentException("Invalid tagging vocabulary");
		}
		return new TaggingModelRequest(TaggingPlaybook.VERSION, oracleId, fallbackCardId,
				faces.stream().sorted(Comparator.comparingInt(TaggingModelFace::index)).toList(),
				keywords, layout, activeVocabulary);
	}
}
