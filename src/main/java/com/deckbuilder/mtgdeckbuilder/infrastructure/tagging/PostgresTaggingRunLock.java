package com.deckbuilder.mtgdeckbuilder.infrastructure.tagging;

import com.deckbuilder.mtgdeckbuilder.application.tagging.TaggingRunLock;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Objects;
import java.util.Optional;

/**
 * PostgreSQL session-level advisory lock that allows one active tagging run per
 * database. A retained connection owns the lock so release happens on the same
 * session; closing the connection also releases it if the session dies.
 */
@Component
public class PostgresTaggingRunLock implements TaggingRunLock {
	/** Fixed key distinct from the import lock ("MTGTAGLK" in ASCII hex). */
	static final long LOCK_KEY = 0x4D54475441474C4BL;
	private static final String TRY_LOCK = "SELECT pg_try_advisory_lock(?)";
	private static final String UNLOCK = "SELECT pg_advisory_unlock(?)";

	private final DataSource dataSource;

	public PostgresTaggingRunLock(DataSource dataSource) {
		this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
	}

	@Override
	public Optional<Acquired> tryAcquire() {
		final Connection connection;
		try {
			connection = this.dataSource.getConnection();
		} catch (SQLException exception) {
			throw unavailable(exception);
		}
		try {
			if (!tryLock(connection)) {
				connection.close();
				return Optional.empty();
			}
			return Optional.of(new HeldLock(connection));
		} catch (SQLException exception) {
			closeQuietly(connection);
			throw unavailable(exception);
		}
	}

	private static boolean tryLock(Connection connection) throws SQLException {
		try (PreparedStatement statement = connection.prepareStatement(TRY_LOCK)) {
			statement.setLong(1, LOCK_KEY);
			try (ResultSet resultSet = statement.executeQuery()) {
				return resultSet.next() && resultSet.getBoolean(1);
			}
		}
	}

	private static void closeQuietly(Connection connection) {
		try {
			connection.close();
		} catch (SQLException ignored) {
			// Closing is best-effort; the caller already has a lock failure to report.
		}
	}

	private static IllegalStateException unavailable(SQLException exception) {
		return new IllegalStateException("TAGGING_RUN_LOCK_UNAVAILABLE", exception);
	}

	private static final class HeldLock implements Acquired {
		private final Connection connection;
		private boolean released;

		private HeldLock(Connection connection) {
			this.connection = connection;
		}

		@Override
		public void close() {
			if (this.released) {
				return;
			}
			this.released = true;
			try {
				try (PreparedStatement statement = this.connection.prepareStatement(UNLOCK)) {
					statement.setLong(1, LOCK_KEY);
					statement.execute();
				}
			} catch (SQLException ignored) {
				// Closing the dedicated connection releases the session lock anyway.
			} finally {
				closeQuietly(this.connection);
			}
		}
	}
}
