package com.deckbuilder.mtgdeckbuilder.application.tagging;

import java.util.Collection;
import java.util.Map;

public interface TaggingHistoryReader {
	Map<TaggingIdentity, TaggingPriorResult> latestSuccessful(Collection<TaggingIdentity> identities);
}
