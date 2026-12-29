package com.deckbuilder.mtgdeckbuilder.application.tagging;

import java.util.Optional;

/**
 * Process-wide execution guard for tagging runs. It is acquired before a run
 * reads the catalog or touches recommendations and released when the run ends.
 */
public interface TaggingRunLock {
	Optional<Acquired> tryAcquire();

	interface Acquired extends AutoCloseable {
		@Override
		void close();
	}
}
