package com.deckbuilder.mtgdeckbuilder.application.tagging;

public interface TaggingVocabularyReader {
	TaggingVocabularySnapshot current(boolean persist);
}
