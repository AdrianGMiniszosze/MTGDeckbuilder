package com.deckbuilder.mtgdeckbuilder.infrastructure;

import com.deckbuilder.mtgdeckbuilder.infrastructure.model.SetEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Set Repository Integration Tests")
class SetRepositoryIntegrationTest extends PostgresDataJpaTest {

	@Autowired
	private SetRepository setRepository;

	private SetEntity modernHorizons3;

	@BeforeEach
	void setUp() {
		this.modernHorizons3 = save("Modern Horizons 3", "MH3", LocalDate.of(2024, 6, 14));
		save("Modern Masters", "MMA", LocalDate.of(2013, 6, 7));
		save("Limited Edition Alpha", "LEA", LocalDate.of(1993, 8, 5));
		save("Promo Pack", "PPK", null);
		save("100% Pure", "PCT", LocalDate.of(2020, 1, 1));
		save("Under_score", "UND", LocalDate.of(2020, 1, 1));
		this.setRepository.flush();
	}

	@Test
	@DisplayName("Should order by release date descending, nulls last, then name and id")
	void shouldOrderSets() {
		// When
		final Page<SetEntity> page = this.setRepository.findAllOrdered(PageRequest.of(0, 10));

		// Then
		assertThat(page.getContent()).extracting(SetEntity::getCode)
			.containsExactly("MH3", "PCT", "UND", "MMA", "LEA", "PPK");
		assertThat(page.getTotalElements()).isEqualTo(6);
	}

	@Test
	@DisplayName("Should find by name substring case-insensitively")
	void shouldSearchByName() {
		// When
		final Page<SetEntity> page = this.setRepository.searchOrdered("%modern%", PageRequest.of(0, 10));

		// Then
		assertThat(page.getContent()).extracting(SetEntity::getCode).containsExactly("MH3", "MMA");
		assertThat(page.getTotalElements()).isEqualTo(2);
	}

	@Test
	@DisplayName("Should find by code substring case-insensitively")
	void shouldSearchByCode() {
		// When
		final Page<SetEntity> page = this.setRepository.searchOrdered("%mh3%", PageRequest.of(0, 10));

		// Then
		assertThat(page.getContent()).containsExactly(this.modernHorizons3);
		assertThat(page.getTotalElements()).isEqualTo(1);
	}

	@Test
	@DisplayName("Should match the query case-insensitively")
	void shouldSearchCaseInsensitively() {
		// When
		final Page<SetEntity> page = this.setRepository.searchOrdered("%MODERN%", PageRequest.of(0, 10));

		// Then
		assertThat(page.getContent()).extracting(SetEntity::getCode).containsExactly("MH3", "MMA");
	}

	@Test
	@DisplayName("Should treat percent as a literal character")
	void shouldMatchLiteralPercent() {
		// When
		final Page<SetEntity> page = this.setRepository.searchOrdered("%100\\%%", PageRequest.of(0, 10));

		// Then
		assertThat(page.getContent()).extracting(SetEntity::getCode).containsExactly("PCT");
	}

	@Test
	@DisplayName("Should treat underscore as a literal character")
	void shouldMatchLiteralUnderscore() {
		// When
		final Page<SetEntity> page = this.setRepository.searchOrdered("%\\_%", PageRequest.of(0, 10));

		// Then
		assertThat(page.getContent()).extracting(SetEntity::getCode).containsExactly("UND");
	}

	@Test
	@DisplayName("Should paginate without repeating or omitting sets")
	void shouldPaginate() {
		// When
		final Page<SetEntity> first = this.setRepository.findAllOrdered(PageRequest.of(0, 2));
		final Page<SetEntity> second = this.setRepository.findAllOrdered(PageRequest.of(1, 2));

		// Then
		assertThat(first.getContent()).extracting(SetEntity::getCode).containsExactly("MH3", "PCT");
		assertThat(second.getContent()).extracting(SetEntity::getCode).containsExactly("UND", "MMA");
		assertThat(first.getTotalElements()).isEqualTo(6);
		assertThat(second.getTotalElements()).isEqualTo(6);
		assertThat(second.getContent()).doesNotContainAnyElementsOf(first.getContent());
	}

	@Test
	@DisplayName("Should return an empty page when nothing matches")
	void shouldReturnEmptyPage() {
		// When
		final Page<SetEntity> page = this.setRepository.searchOrdered("%zzz%", PageRequest.of(0, 10));

		// Then
		assertThat(page.getContent()).isEmpty();
		assertThat(page.getTotalElements()).isZero();
	}

	private SetEntity save(String name, String code, LocalDate releasedAt) {
		final SetEntity set = new SetEntity();
		set.setName(name);
		set.setCode(code);
		set.setReleasedAt(releasedAt);
		return this.setRepository.save(set);
	}
}
