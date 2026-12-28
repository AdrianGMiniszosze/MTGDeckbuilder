package com.deckbuilder.mtgdeckbuilder.application.tagging;

import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingModelRequest;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingModelResponse;

public class DisabledTaggingModelClient implements TaggingModelClient {
	@Override
	public String provider() {
		return "disabled";
	}

	@Override
	public String model() {
		return "disabled";
	}

	@Override
	public TaggingModelResponse generate(TaggingModelRequest request) {
		throw new TaggingClientDisabledException();
	}
}
