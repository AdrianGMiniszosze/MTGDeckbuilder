package com.deckbuilder.mtgdeckbuilder.application.tagging;

import java.util.Map;

public interface TaggingHistoryReader {
	Map<TaggingIdentity, TaggingPriorResult> latestSuccessful();
}
