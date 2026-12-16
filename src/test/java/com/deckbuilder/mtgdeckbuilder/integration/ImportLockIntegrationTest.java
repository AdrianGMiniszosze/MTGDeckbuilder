package com.deckbuilder.mtgdeckbuilder.integration;

import com.deckbuilder.mtgdeckbuilder.infrastructure.importer.ImportLock;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Import advisory lock integration tests")
class ImportLockIntegrationTest extends PostgresIntegrationTest {

	@Autowired
	private DataSource dataSource;

	@Test
	@DisplayName("Should hold the lock in one session and release it on close")
	void shouldAcquireAndReleaseLock() throws Exception {
		final Optional<ImportLock> first = ImportLock.tryAcquire(this.dataSource);
		assertThat(first).isPresent();
		try (ImportLock held = first.get()) {
			assertThat(ImportLock.tryAcquire(this.dataSource)).isEmpty();
			held.close();
			held.close();
			try (ImportLock reacquired = ImportLock.tryAcquire(this.dataSource).orElseThrow()) {
				assertThat(reacquired).isNotNull();
			}
		}
		assertThat(ImportLock.tryAcquire(this.dataSource)).isPresent().get().satisfies(lock -> {
			try {
				lock.close();
			} catch (SQLException exception) {
				throw new AssertionError(exception);
			}
		});
	}
}
