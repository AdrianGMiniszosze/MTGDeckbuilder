package com.deckbuilder.mtgdeckbuilder.infrastructure.implement;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.sql.Date;
import java.time.LocalDate;
import java.util.Calendar;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Card repository legacy date conversion")
class CardRepositoryImplDateTest {

	@Test
	@DisplayName("Should normalise null, LocalDate, SQL Date and legacy Date values")
	void shouldConvertLegacyDateValues() {
		assertThat(CardRepositoryImpl.toLocalDate(null)).isNull();
		assertThat(CardRepositoryImpl.toLocalDate(LocalDate.of(2024, 2, 1))).isEqualTo(LocalDate.of(2024, 2, 1));
		assertThat(CardRepositoryImpl.toLocalDate(Date.valueOf("2024-02-01"))).isEqualTo(LocalDate.of(2024, 2, 1));
		final Calendar calendar = Calendar.getInstance();
		calendar.clear();
		calendar.set(2024, Calendar.FEBRUARY, 1, 12, 0, 0);
		assertThat(CardRepositoryImpl.toLocalDate(calendar.getTime())).isNotNull();
		assertThat(CardRepositoryImpl.toLocalDate("not-a-date")).isNull();
	}
}
