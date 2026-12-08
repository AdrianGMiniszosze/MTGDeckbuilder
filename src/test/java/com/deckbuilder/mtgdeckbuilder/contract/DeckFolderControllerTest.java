package com.deckbuilder.mtgdeckbuilder.contract;

import com.deckbuilder.apigenerator.openapi.api.model.FolderDTO;
import com.deckbuilder.apigenerator.openapi.api.model.FolderRenameRequestDTO;
import com.deckbuilder.apigenerator.openapi.api.model.FolderRequestDTO;
import com.deckbuilder.mtgdeckbuilder.application.DeckFolderService;
import com.deckbuilder.mtgdeckbuilder.contract.mapper.DeckFolderMapper;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.CurrentActorProvider;
import com.deckbuilder.mtgdeckbuilder.model.Actor;
import com.deckbuilder.mtgdeckbuilder.model.DeckFolder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Deck Folder Controller Tests")
class DeckFolderControllerTest {

	@Mock
	private DeckFolderService deckFolderService;

	@Mock
	private DeckFolderMapper deckFolderMapper;

	@Mock
	private CurrentActorProvider currentActorProvider;

	@InjectMocks
	private DeckFolderController controller;

	private static final Actor ACTOR = new Actor(10L, "folderuser", false);

	@BeforeEach
	void setUp() {
		lenient().when(this.currentActorProvider.requireActor()).thenReturn(ACTOR);
	}

	@Test
	@DisplayName("Should list the caller's folders")
	void shouldListFolders() {
		// Given
		final DeckFolder folder = DeckFolder.builder().id(1L).userId(10L).name("Trading").build();
		when(this.deckFolderService.findAll(10L)).thenReturn(List.of(folder));
		when(this.deckFolderMapper.toDto(folder)).thenReturn(folderDTO(1, "Trading"));

		// When
		final ResponseEntity<List<FolderDTO>> response = this.controller.listFolders();

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody()).singleElement()
			.satisfies(dto -> assertThat(dto.getName()).isEqualTo("Trading"));
	}

	@Test
	@DisplayName("Should create a folder and return 201")
	void shouldCreateFolder() {
		// Given
		final FolderRequestDTO request = FolderRequestDTO.builder().name("Trading").build();
		final DeckFolder folder = DeckFolder.builder().id(1L).userId(10L).name("Trading").build();
		when(this.deckFolderService.create(10L, "Trading", null)).thenReturn(folder);
		when(this.deckFolderMapper.toDto(folder)).thenReturn(folderDTO(1, "Trading"));

		// When
		final ResponseEntity<FolderDTO> response = this.controller.createFolder(request);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		assertThat(response.getBody().getId()).isEqualTo(1);
	}

	@Test
	@DisplayName("Should create a child folder with a parent id")
	void shouldCreateChildFolder() {
		// Given
		final FolderRequestDTO request = FolderRequestDTO.builder().name("Binder").parent_id(5).build();
		final DeckFolder folder = DeckFolder.builder().id(2L).parentId(5L).name("Binder").build();
		when(this.deckFolderService.create(10L, "Binder", 5L)).thenReturn(folder);
		when(this.deckFolderMapper.toDto(folder)).thenReturn(folderDTO(2, "Binder"));

		// When
		this.controller.createFolder(request);

		// Then
		verify(this.deckFolderService).create(10L, "Binder", 5L);
	}

	@Test
	@DisplayName("Should rename a folder")
	void shouldRenameFolder() {
		// Given
		final FolderRenameRequestDTO request = FolderRenameRequestDTO.builder().name("Trade").build();
		final DeckFolder folder = DeckFolder.builder().id(1L).name("Trade").build();
		when(this.deckFolderService.rename(10L, 1L, "Trade")).thenReturn(folder);
		when(this.deckFolderMapper.toDto(folder)).thenReturn(folderDTO(1, "Trade"));

		// When
		final ResponseEntity<FolderDTO> response = this.controller.renameFolder(1, request);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody().getName()).isEqualTo("Trade");
	}

	@Test
	@DisplayName("Should delete a folder and return 204")
	void shouldDeleteFolder() {
		// When
		final ResponseEntity<Void> response = this.controller.deleteFolder(1);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
		verify(this.deckFolderService).delete(10L, 1L);
	}

	private static FolderDTO folderDTO(int id, String name) {
		return FolderDTO.builder().id(id).user_id(10).name(name)
			.creation_date(LocalDateTime.now()).last_modification(LocalDateTime.now()).build();
	}
}
