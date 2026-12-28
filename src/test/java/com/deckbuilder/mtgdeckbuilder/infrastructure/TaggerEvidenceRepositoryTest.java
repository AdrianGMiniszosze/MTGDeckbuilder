package com.deckbuilder.mtgdeckbuilder.infrastructure;

import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.TaggerMappingConflictException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TaggerEvidenceRepositoryTest {
	@Test
	void translatesConcurrentActiveMappingInsertRaceIntoControlledConflict() {
		final JdbcTemplate jdbc = mock(JdbcTemplate.class);
		when(jdbc.queryForObject(anyString(), eq(Boolean.class), any(Object[].class))).thenReturn(true);
		when(jdbc.queryForObject(contains("SELECT status"), eq(String.class), any(Object[].class)))
				.thenReturn("active");
		when(jdbc.query(contains("SELECT id FROM tagger_canonical_tag_mappings"), any(RowMapper.class),
				any(Object[].class))).thenReturn(List.of());
		when(jdbc.update(contains("INSERT INTO tagger_canonical_tag_mappings"), any(Object[].class)))
				.thenThrow(new DuplicateKeyException("duplicate key"));
		final TaggerEvidenceRepository repository = new TaggerEvidenceRepository(jdbc, new ObjectMapper());

		assertThatThrownBy(() -> repository.upsertMapping(UUID.randomUUID(), UUID.randomUUID(), "admin"))
				.isInstanceOf(TaggerMappingConflictException.class)
				.hasMessage("A concurrent Tagger mapping already exists");
	}
}
