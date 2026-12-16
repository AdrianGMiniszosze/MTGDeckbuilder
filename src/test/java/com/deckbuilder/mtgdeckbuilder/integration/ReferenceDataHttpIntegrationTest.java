package com.deckbuilder.mtgdeckbuilder.integration;

import com.deckbuilder.mtgdeckbuilder.infrastructure.FormatRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.TagRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.UserRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.UserEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.JwtService;
import com.deckbuilder.mtgdeckbuilder.model.User;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("Reference data HTTP integration tests")
@Transactional
@AutoConfigureMockMvc
class ReferenceDataHttpIntegrationTest extends PostgresIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private FormatRepository formatRepository;

	@Autowired
	private TagRepository tagRepository;

	@Autowired
	private JwtService jwtService;

	@Autowired
	private ObjectMapper objectMapper;

	private String adminBearer;

	@BeforeEach
	void setUp() {
		final UserEntity admin = new UserEntity();
		admin.setName("Reference Admin");
		admin.setUsername("referenceadmin");
		admin.setEmail("referenceadmin@example.com");
		admin.setCountry("USA");
		admin.setHashedPassword("hashed-password");
		admin.setRole("ADMIN");
		admin.setIsActive(true);
		admin.setEmailVerifiedAt(LocalDateTime.now());
		admin.setCreatedAt(LocalDateTime.now());
		this.userRepository.save(admin);
		this.adminBearer = "Bearer " + this.jwtService.issueAccessToken(User.builder()
			.id(admin.getId())
			.username(admin.getUsername())
			.role(admin.getRole())
			.build());
	}

	@Test
	@DisplayName("Should manage formats over HTTP with admin access")
	void shouldManageFormats() throws Exception {
		final String body = this.mockMvc.perform(post("/formats")
				.header("Authorization", this.adminBearer)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
					{"format_name":"Pioneer HTTP","description":"Created","min_deck_size":60,
					 "max_deck_size":80,"max_sideboard_size":15,"max_copies":4,
					 "singleton":false,"requires_commander":false,"tracks_legality":true}
					"""))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.format_name").value("Pioneer HTTP"))
			.andExpect(jsonPath("$.min_deck_size").value(60))
			.andReturn().getResponse().getContentAsString();
		final long id = this.objectMapper.readTree(body).get("id").asLong();

		this.mockMvc.perform(get("/formats/{id}", id))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.format_name").value("Pioneer HTTP"));

		this.mockMvc.perform(get("/formats"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[?(@.id == " + id + ")].format_name").value("Pioneer HTTP"));

		this.mockMvc.perform(put("/formats/{id}", id)
				.header("Authorization", this.adminBearer)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
					{"format_name":"Pioneer HTTP 2","description":"Updated","min_deck_size":60,
					 "max_deck_size":60,"max_sideboard_size":15,"max_copies":4,
					 "singleton":false,"requires_commander":false,"tracks_legality":false}
					"""))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.format_name").value("Pioneer HTTP 2"))
			.andExpect(jsonPath("$.max_deck_size").value(60))
			.andExpect(jsonPath("$.tracks_legality").value(false));

		this.mockMvc.perform(delete("/formats/{id}", id)
				.header("Authorization", this.adminBearer))
			.andExpect(status().isNoContent());
		assertThat(this.formatRepository.findById(id)).isEmpty();

		this.mockMvc.perform(delete("/formats/{id}", id)
				.header("Authorization", this.adminBearer))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.error").value("FORMAT_NOT_FOUND"));
		this.mockMvc.perform(get("/formats/{id}", 999999))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.error").value("FORMAT_NOT_FOUND"));
	}

	@Test
	@DisplayName("Should manage tags over HTTP with admin access")
	void shouldManageTags() throws Exception {
		final String body = this.mockMvc.perform(post("/tags")
				.header("Authorization", this.adminBearer)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"reference-tag\"}"))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.name").value("reference-tag"))
			.andReturn().getResponse().getContentAsString();
		final JsonNode created = this.objectMapper.readTree(body);
		final long id = created.get("id").asLong();

		this.mockMvc.perform(get("/tags/{id}", id))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.name").value("reference-tag"));

		this.mockMvc.perform(get("/tags").param("pagesize", "100"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[?(@.id == " + id + ")].name").value("reference-tag"));

		this.mockMvc.perform(put("/tags/{id}", id)
				.header("Authorization", this.adminBearer)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"reference-tag-2\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.name").value("reference-tag-2"));

		this.mockMvc.perform(delete("/tags/{id}", id)
				.header("Authorization", this.adminBearer))
			.andExpect(status().isNoContent());
		assertThat(this.tagRepository.findById(id)).isEmpty();
		this.mockMvc.perform(get("/tags/{id}", 999999))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.error").value("TAG_NOT_FOUND"));
	}
}
