package com.deckbuilder.mtgdeckbuilder.application.tagging;

import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingModelRequest;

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
	public String generate(TaggingModelRequest request) {
		throw new TaggingClientDisabledException();
	}
}
