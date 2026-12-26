package com.deckbuilder.mtgdeckbuilder.integration;

import com.deckbuilder.mtgdeckbuilder.infrastructure.SetRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.SetEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("Set Endpoint Integration Tests")
@Transactional
@AutoConfigureMockMvc
class SetIntegrationTest extends PostgresIntegrationTest {

	@Autowired
	private SetRepository setRepository;

	@Autowired
	private MockMvc mockMvc;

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
	@DisplayName("Should return the paginated wrapper with defaults")
	void shouldListSets() throws Exception {
		this.mockMvc.perform(get("/sets"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.sets.length()").value(6))
			.andExpect(jsonPath("$.total_count").value(6))
			.andExpect(jsonPath("$.page_info.current_page").value(0))
			.andExpect(jsonPath("$.page_info.page_size").value(20))
			.andExpect(jsonPath("$.page_info.total_pages").value(1))
			.andExpect(jsonPath("$.page_info.has_next_page").value(false))
			.andExpect(jsonPath("$.page_info.has_previous_page").value(false))
			.andExpect(jsonPath("$.sets[0].code").value("MH3"));
	}

	@Test
	@DisplayName("Should search by code and by name")
	void shouldSearchByCodeAndName() throws Exception {
		this.mockMvc.perform(get("/sets").param("q", "MH3"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.sets.length()").value(1))
			.andExpect(jsonPath("$.sets[0].code").value("MH3"))
			.andExpect(jsonPath("$.total_count").value(1));

		this.mockMvc.perform(get("/sets").param("q", "modern"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.sets.length()").value(2))
			.andExpect(jsonPath("$.sets[0].code").value("MH3"))
			.andExpect(jsonPath("$.sets[1].code").value("MMA"))
			.andExpect(jsonPath("$.total_count").value(2));
	}

	@Test
	@DisplayName("Should treat LIKE wildcards as literal characters")
	void shouldMatchWildcardsLiterally() throws Exception {
		this.mockMvc.perform(get("/sets").param("q", "%"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.sets.length()").value(1))
			.andExpect(jsonPath("$.sets[0].code").value("PCT"))
			.andExpect(jsonPath("$.total_count").value(1));

		this.mockMvc.perform(get("/sets").param("q", "_"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.sets.length()").value(1))
			.andExpect(jsonPath("$.sets[0].code").value("UND"))
			.andExpect(jsonPath("$.total_count").value(1));
	}

	@Test
	@DisplayName("Should ignore a blank query")
	void shouldIgnoreBlankQuery() throws Exception {
		this.mockMvc.perform(get("/sets").param("q", "   "))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.sets.length()").value(6))
			.andExpect(jsonPath("$.total_count").value(6));
	}

	@Test
	@DisplayName("Should paginate without repeating or omitting sets")
	void shouldPaginate() throws Exception {
		this.mockMvc.perform(get("/sets").param("pageSize", "2").param("pageNumber", "1"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.sets.length()").value(2))
			.andExpect(jsonPath("$.sets[0].code").value("UND"))
			.andExpect(jsonPath("$.sets[1].code").value("MMA"))
			.andExpect(jsonPath("$.total_count").value(6))
			.andExpect(jsonPath("$.page_info.current_page").value(1))
			.andExpect(jsonPath("$.page_info.page_size").value(2))
			.andExpect(jsonPath("$.page_info.total_pages").value(3))
			.andExpect(jsonPath("$.page_info.has_next_page").value(true))
			.andExpect(jsonPath("$.page_info.has_previous_page").value(true));
	}

	@Test
	@DisplayName("Should clamp the page size and coherently answer an out-of-range page")
	void shouldClampAndHandleOutOfRangePage() throws Exception {
		this.mockMvc.perform(get("/sets").param("pageSize", "500"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.page_info.page_size").value(100))
			.andExpect(jsonPath("$.sets.length()").value(6));

		this.mockMvc.perform(get("/sets").param("pageNumber", "99"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.sets.length()").value(0))
			.andExpect(jsonPath("$.total_count").value(6))
			.andExpect(jsonPath("$.page_info.current_page").value(99))
			.andExpect(jsonPath("$.page_info.total_pages").value(1))
			.andExpect(jsonPath("$.page_info.has_next_page").value(false))
			.andExpect(jsonPath("$.page_info.has_previous_page").value(true));

		this.mockMvc.perform(get("/sets").param("pageNumber", String.valueOf(Integer.MAX_VALUE)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.sets.length()").value(0))
			.andExpect(jsonPath("$.page_info.current_page").value(10_000));
	}

	@Test
	@DisplayName("Should keep GET /sets/{id} unchanged")
	void shouldGetSetById() throws Exception {
		this.mockMvc.perform(get("/sets/{id}", this.modernHorizons3.getId()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value(this.modernHorizons3.getId().intValue()))
			.andExpect(jsonPath("$.name").value("Modern Horizons 3"))
			.andExpect(jsonPath("$.code").value("MH3"));
	}

	private SetEntity save(String name, String code, LocalDate releasedAt) {
		final SetEntity set = new SetEntity();
		set.setName(name);
		set.setCode(code);
		set.setReleasedAt(releasedAt);
		return this.setRepository.save(set);
	}
}
