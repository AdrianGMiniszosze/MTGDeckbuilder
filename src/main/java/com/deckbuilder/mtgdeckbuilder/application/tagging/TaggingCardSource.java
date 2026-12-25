package com.deckbuilder.mtgdeckbuilder.application.tagging;

import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingRunRequest;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingVocabularyEntry;

import java.util.List;

public interface TaggingCardSource {
	List<TaggingCardInput> load(TaggingRunRequest request, List<TaggingVocabularyEntry> vocabulary);
}
