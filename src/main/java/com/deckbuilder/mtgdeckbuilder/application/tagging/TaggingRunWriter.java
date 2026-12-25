package com.deckbuilder.mtgdeckbuilder.application.tagging;

import com.deckbuilder.mtgdeckbuilder.model.tagging.ValidatedTaggingOutput;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingRunRequest;

import java.util.UUID;

public interface TaggingRunWriter {
	TaggingRunContext startRun(TaggingRunRequest request, TaggingVocabularySnapshot vocabulary,
			String provider, String model);

	void writeOutput(TaggingRunContext run, TaggingCardInput card, ValidatedTaggingOutput output);

	void writeFailure(TaggingRunContext run, TaggingCardInput card, String errorCode);

	void writeSkipped(TaggingRunContext run, TaggingCardInput card);

	void finishRun(TaggingRunContext run, int processed, int skipped, int proposed, int abstained,
			int failed, long elapsedMillis);
}
