package com.deckbuilder.mtgdeckbuilder.application.tagging;

import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingRunRequest;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingVocabularyEntry;

import java.util.List;

public interface TaggingCardSource {
	TaggingCardPage loadPage(TaggingRunRequest request, List<TaggingVocabularyEntry> vocabulary,
			TaggingCardCursor after, int pageSize);
}
