package com.deckbuilder.mtgdeckbuilder.infrastructure.importer;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("Ruling Import DAO Tests")
class RulingImportDaoTest {

	@Mock
	private JdbcTemplate jdbcTemplate;

	@Test
	@DisplayName("Should treat a missing staged count as zero")
	void shouldTreatMissingCountAsZero() {
		final UUID runId = UUID.randomUUID();
		when(this.jdbcTemplate.queryForObject(anyString(), eq(Integer.class), eq(runId)))
			.thenReturn(null, 2);

		final RulingImportDao dao = new RulingImportDao(this.jdbcTemplate);

		assertThat(dao.countStaged(runId)).isZero();
		assertThat(dao.countStaged(runId)).isEqualTo(2);
	}
}
