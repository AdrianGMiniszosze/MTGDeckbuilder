package com.deckbuilder.mtgdeckbuilder.application.tagging;

import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingModelRequest;

public interface TaggingModelClient {
	String provider();

	String model();

	String generate(TaggingModelRequest request);
}
