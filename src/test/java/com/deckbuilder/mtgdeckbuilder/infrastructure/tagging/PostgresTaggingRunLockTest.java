package com.deckbuilder.mtgdeckbuilder.infrastructure.tagging;

import com.deckbuilder.mtgdeckbuilder.application.tagging.TaggingRunLock;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PostgresTaggingRunLockTest {
	private static final String TRY_LOCK = "SELECT pg_try_advisory_lock(?)";
	private static final String UNLOCK = "SELECT pg_advisory_unlock(?)";

	@Test
	void acquiresUsesAndReleasesSessionAdvisoryLockOnce() throws Exception {
		final DataSource dataSource = mock(DataSource.class);
		final Connection connection = mock(Connection.class);
		final PreparedStatement lockStatement = mock(PreparedStatement.class);
		final PreparedStatement unlockStatement = mock(PreparedStatement.class);
		final ResultSet resultSet = mock(ResultSet.class);
		when(dataSource.getConnection()).thenReturn(connection);
		when(connection.prepareStatement(TRY_LOCK)).thenReturn(lockStatement);
		when(connection.prepareStatement(UNLOCK)).thenReturn(unlockStatement);
		when(lockStatement.executeQuery()).thenReturn(resultSet);
		when(resultSet.next()).thenReturn(true);
		when(resultSet.getBoolean(1)).thenReturn(true);

		final Optional<TaggingRunLock.Acquired> acquired =
				new PostgresTaggingRunLock(dataSource).tryAcquire();

		assertThat(acquired).isPresent();
		verify(lockStatement).setLong(1, PostgresTaggingRunLock.LOCK_KEY);
		verify(resultSet).getBoolean(1);
		acquired.get().close();
		verify(unlockStatement).setLong(1, PostgresTaggingRunLock.LOCK_KEY);
		verify(unlockStatement).execute();
		verify(connection).close();
		acquired.get().close();
		verify(connection, times(1)).close();
		verify(unlockStatement, times(1)).execute();
	}

	@Test
	void returnsEmptyAndClosesConnectionWhenLockIsHeldOrMissing() throws Exception {
		final DataSource dataSource = mock(DataSource.class);
		final Connection missingRowConnection = mock(Connection.class);
		final PreparedStatement missingRowStatement = mock(PreparedStatement.class);
		final ResultSet missingRow = mock(ResultSet.class);
		when(dataSource.getConnection()).thenReturn(missingRowConnection);
		when(missingRowConnection.prepareStatement(TRY_LOCK)).thenReturn(missingRowStatement);
		when(missingRowStatement.executeQuery()).thenReturn(missingRow);
		when(missingRow.next()).thenReturn(false);

		assertThat(new PostgresTaggingRunLock(dataSource).tryAcquire()).isEmpty();
		verify(missingRowConnection).close();
		verify(missingRow, never()).getBoolean(1);

		final Connection heldConnection = mock(Connection.class);
		final PreparedStatement heldStatement = mock(PreparedStatement.class);
		final ResultSet heldResult = mock(ResultSet.class);
		when(dataSource.getConnection()).thenReturn(heldConnection);
		when(heldConnection.prepareStatement(TRY_LOCK)).thenReturn(heldStatement);
		when(heldStatement.executeQuery()).thenReturn(heldResult);
		when(heldResult.next()).thenReturn(true);
		when(heldResult.getBoolean(1)).thenReturn(false);

		assertThat(new PostgresTaggingRunLock(dataSource).tryAcquire()).isEmpty();
		verify(heldConnection).close();
	}

	@Test
	void wrapsConnectionAndQueryFailuresAsLockUnavailable() throws Exception {
		final DataSource downDataSource = mock(DataSource.class);
		when(downDataSource.getConnection()).thenThrow(new SQLException("connection down"));

		assertThatThrownBy(() -> new PostgresTaggingRunLock(downDataSource).tryAcquire())
				.isInstanceOf(IllegalStateException.class)
				.hasMessage("TAGGING_RUN_LOCK_UNAVAILABLE")
				.hasCauseInstanceOf(SQLException.class);

		final DataSource queryDataSource = mock(DataSource.class);
		final Connection queryConnection = mock(Connection.class);
		when(queryDataSource.getConnection()).thenReturn(queryConnection);
		when(queryConnection.prepareStatement(TRY_LOCK)).thenThrow(new SQLException("query failed"));

		assertThatThrownBy(() -> new PostgresTaggingRunLock(queryDataSource).tryAcquire())
				.isInstanceOf(IllegalStateException.class)
				.hasMessage("TAGGING_RUN_LOCK_UNAVAILABLE");
		verify(queryConnection).close();

		final DataSource closeDataSource = mock(DataSource.class);
		final Connection closeFailureConnection = mock(Connection.class);
		final PreparedStatement statement = mock(PreparedStatement.class);
		final ResultSet resultSet = mock(ResultSet.class);
		when(closeDataSource.getConnection()).thenReturn(closeFailureConnection);
		when(closeFailureConnection.prepareStatement(TRY_LOCK)).thenReturn(statement);
		when(statement.executeQuery()).thenReturn(resultSet);
		when(resultSet.next()).thenReturn(false);
		doThrow(new SQLException("close failed")).when(closeFailureConnection).close();

		assertThatThrownBy(() -> new PostgresTaggingRunLock(closeDataSource).tryAcquire())
				.isInstanceOf(IllegalStateException.class)
				.hasMessage("TAGGING_RUN_LOCK_UNAVAILABLE");
		verify(closeFailureConnection, times(2)).close();
	}

	@Test
	void heldLockSwallowsUnlockAndCloseFailuresAndRequiresDataSource() throws Exception {
		assertThatThrownBy(() -> new PostgresTaggingRunLock(null)).isInstanceOf(NullPointerException.class);

		final DataSource dataSource = mock(DataSource.class);
		final Connection connection = mock(Connection.class);
		final PreparedStatement lockStatement = mock(PreparedStatement.class);
		final ResultSet resultSet = mock(ResultSet.class);
		when(dataSource.getConnection()).thenReturn(connection);
		when(connection.prepareStatement(TRY_LOCK)).thenReturn(lockStatement);
		when(lockStatement.executeQuery()).thenReturn(resultSet);
		when(resultSet.next()).thenReturn(true);
		when(resultSet.getBoolean(1)).thenReturn(true);
		when(connection.prepareStatement(UNLOCK)).thenThrow(new SQLException("unlock failed"));
		doThrow(new SQLException("close failed")).when(connection).close();

		final var acquired = new PostgresTaggingRunLock(dataSource).tryAcquire().orElseThrow();

		acquired.close();
		verify(connection).close();
	}
}
