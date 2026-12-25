package com.deckbuilder.mtgdeckbuilder.application.tagging;

import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingModelRequest;

public record TaggingCardInput(TaggingModelRequest request, String contentFingerprint) {
}
