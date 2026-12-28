package com.deckbuilder.mtgdeckbuilder.application.tagging;

import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingModelRequest;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingModelResponse;

public interface TaggingModelClient {
	String provider();

	String model();

	TaggingModelResponse generate(TaggingModelRequest request);
}
