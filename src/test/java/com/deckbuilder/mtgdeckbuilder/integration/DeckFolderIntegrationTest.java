package com.deckbuilder.mtgdeckbuilder.integration;

import com.deckbuilder.mtgdeckbuilder.application.DeckFolderService;
import com.deckbuilder.mtgdeckbuilder.application.DeckService;
import com.deckbuilder.mtgdeckbuilder.infrastructure.DeckRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.FormatRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.UserRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.FormatEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.UserEntity;
import com.deckbuilder.mtgdeckbuilder.model.Deck;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("Deck Folder Integration Tests")
@Transactional
@AutoConfigureMockMvc
@WithMockUser(username = "folderuser")
class DeckFolderIntegrationTest extends PostgresIntegrationTest {

	@Autowired
	private DeckFolderService deckFolderService;

	@Autowired
	private DeckService deckService;

	@Autowired
	private DeckRepository deckRepository;

	@Autowired
	private FormatRepository formatRepository;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private MockMvc mockMvc;

	private UserEntity user;
	private UserEntity otherUser;
	private FormatEntity format;
	private Deck deck;

	@BeforeEach
	void setUp() {
		this.user = createUser("folderuser", "folder@example.com");
		this.otherUser = createUser("otherfolder", "otherfolder@example.com");
		this.format = this.formatRepository.save(FormatEntity.builder()
			.name("Folder Test")
			.description("No rules")
			.minDeckSize(0)
			.tracksLegality(false)
			.build());
		this.deck = this.deckService.create(Deck.builder()
			.name("Folder Deck")
			.userId(this.user.getId())
			.formatId(this.format.getId())
			.isPrivate(false)
			.build());
	}

	@Test
	@DisplayName("Should create, list, rename and delete folders over HTTP")
	void shouldManageFoldersOverHttp() throws Exception {
		// Given - a root and a child folder
		final String rootBody = this.mockMvc.perform(post("/folders")
				.contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Trading\"}"))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.name").value("Trading"))
			.andReturn().getResponse().getContentAsString();
		final Integer rootId = JsonPath.read(rootBody, "$.id");

		final String childBody = this.mockMvc.perform(post("/folders")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"Binder\",\"parent_id\":" + rootId + "}"))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.parent_id").value(rootId))
			.andReturn().getResponse().getContentAsString();
		final Integer childId = JsonPath.read(childBody, "$.id");

		// Then - list and duplicate
		this.mockMvc.perform(get("/folders"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(2));
		this.mockMvc.perform(post("/folders").contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"Trading\"}"))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.error").value("FOLDER_NAME_CONFLICT"));

		// Then - rename and reject a non-empty delete
		this.mockMvc.perform(put("/folders/{id}", childId).contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"Binder 2\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.name").value("Binder 2"));
		this.mockMvc.perform(delete("/folders/{id}", rootId))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.error").value("FOLDER_NOT_EMPTY"));

		// Then - delete the empty child
		this.mockMvc.perform(delete("/folders/{id}", childId))
			.andExpect(status().isNoContent());
	}

	@Test
	@DisplayName("Should move a deck between folders and back to the root")
	void shouldMoveDeckToFolder() throws Exception {
		// Given
		final Integer folderId = this.deckFolderService.create(this.user.getId(), "Trading", null).getId()
			.intValue();

		// When/Then - move in
		this.mockMvc.perform(put("/decks/{id}/folder", this.deck.getId())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"folder_id\":" + folderId + "}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.folder_id").value(folderId));
		final DeckEntity stored = this.deckRepository.findById(this.deck.getId()).orElseThrow();
		assertThat(stored.getFolderId()).isEqualTo(folderId.longValue());

		// When/Then - move back to the root
		this.mockMvc.perform(put("/decks/{id}/folder", this.deck.getId())
				.contentType(MediaType.APPLICATION_JSON).content("{\"folder_id\":null}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.folder_id").value(nullValue()));
		assertThat(this.deckRepository.findById(this.deck.getId()).orElseThrow().getFolderId()).isNull();
	}

	@Test
	@DisplayName("Should enforce folder renames and non-empty delete over HTTP")
	void shouldEnforceRenameAndDeleteRules() throws Exception {
		final Integer firstId = this.deckFolderService.create(this.user.getId(), "Trading", null).getId().intValue();
		final Integer secondId = this.deckFolderService.create(this.user.getId(), "Binder", null).getId().intValue();
		final Integer childId = this.deckFolderService.create(this.user.getId(), "Child", firstId.longValue()).getId()
			.intValue();

		this.mockMvc.perform(put("/folders/{id}", firstId)
				.contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Trading\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.name").value("Trading"));
		this.mockMvc.perform(put("/folders/{id}", firstId)
				.contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Binder\"}"))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.error").value("FOLDER_NAME_CONFLICT"));
		this.mockMvc.perform(post("/folders").contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"Binder\",\"parent_id\":" + firstId + "}"))
			.andExpect(status().isCreated());
		this.mockMvc.perform(post("/folders").contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"Binder\",\"parent_id\":" + firstId + "}"))
			.andExpect(status().isConflict());
		this.mockMvc.perform(post("/folders").contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"Orphan\",\"parent_id\":999999}"))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.error").value("FOLDER_NOT_FOUND"));
		this.mockMvc.perform(post("/folders").contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"   \"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("INVALID_FOLDER_DATA"));

		this.deckRepository.findById(this.deck.getId()).orElseThrow().setFolderId(secondId.longValue());
		this.deckRepository.flush();
		this.mockMvc.perform(delete("/folders/{id}", secondId))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.error").value("FOLDER_NOT_EMPTY"));
		this.mockMvc.perform(delete("/folders/{id}", childId))
			.andExpect(status().isNoContent());
	}

	@Test
	@DisplayName("Should reject a third level and foreign folders")
	void shouldRejectInvalidHierarchyAndForeignFolders() throws Exception {
		// Given - a root and a child owned by the caller, plus a folder of another user
		final Integer rootId = this.deckFolderService.create(this.user.getId(), "Root", null).getId().intValue();
		final Integer childId = this.deckFolderService.create(this.user.getId(), "Child", rootId.longValue()).getId()
			.intValue();
		final Integer foreignId = this.deckFolderService.create(this.otherUser.getId(), "Foreign", null).getId()
			.intValue();

		// Then - a third level is rejected
		this.mockMvc.perform(post("/folders").contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"Grandchild\",\"parent_id\":" + childId + "}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("INVALID_FOLDER_DATA"));

		// Then - a foreign folder is hidden
		this.mockMvc.perform(put("/folders/{id}", foreignId).contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"Renamed\"}"))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.error").value("FOLDER_NOT_FOUND"));
		this.mockMvc.perform(delete("/folders/{id}", foreignId))
			.andExpect(status().isNotFound());

		// Then - a deck cannot move into another user's folder
		this.mockMvc.perform(put("/decks/{id}/folder", this.deck.getId())
				.contentType(MediaType.APPLICATION_JSON).content("{\"folder_id\":" + foreignId + "}"))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.error").value("FOLDER_NOT_FOUND"));
	}

	private UserEntity createUser(String username, String email) {
		final UserEntity entity = new UserEntity();
		entity.setUsername(username);
		entity.setEmail(email);
		entity.setName(username);
		entity.setHashedPassword("hashedpassword123");
		entity.setCountry("US");
		entity.setCreatedAt(LocalDateTime.now());
		return this.userRepository.save(entity);
	}
}
