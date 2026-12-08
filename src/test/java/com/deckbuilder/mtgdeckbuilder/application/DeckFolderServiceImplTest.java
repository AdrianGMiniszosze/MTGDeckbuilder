package com.deckbuilder.mtgdeckbuilder.application;

import com.deckbuilder.mtgdeckbuilder.application.implement.DeckFolderServiceImpl;
import com.deckbuilder.mtgdeckbuilder.infrastructure.DeckFolderRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.DeckRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.FolderNameConflictException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.FolderNotEmptyException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.FolderNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidFolderDataException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.mapper.DeckFolderEntityMapper;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckFolderEntity;
import com.deckbuilder.mtgdeckbuilder.model.DeckFolder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Deck Folder Service Tests")
class DeckFolderServiceImplTest {

	@Mock
	private DeckFolderRepository deckFolderRepository;

	@Mock
	private DeckRepository deckRepository;

	@Mock
	private DeckFolderEntityMapper deckFolderEntityMapper;

	@InjectMocks
	private DeckFolderServiceImpl service;

	private DeckFolderEntity folder;

	@BeforeEach
	void setUp() {
		this.folder = DeckFolderEntity.builder()
			.id(1L)
			.userId(10L)
			.name("Trading")
			.created(LocalDateTime.of(2026, 1, 1, 0, 0))
			.modified(LocalDateTime.of(2026, 1, 1, 0, 0))
			.build();
	}

	@Test
	@DisplayName("Should list the caller's folders ordered by name")
	void shouldListFolders() {
		// Given
		final DeckFolder model = DeckFolder.builder().id(1L).userId(10L).name("Trading").build();
		when(this.deckFolderRepository.findByUserIdOrderByNameAsc(10L)).thenReturn(List.of(this.folder));
		when(this.deckFolderEntityMapper.toModel(this.folder)).thenReturn(model);

		// When
		final List<DeckFolder> result = this.service.findAll(10L);

		// Then
		assertThat(result).containsExactly(model);
		verify(this.deckFolderRepository).findByUserIdOrderByNameAsc(10L);
	}

	@Test
	@DisplayName("Should create a root folder with a trimmed name")
	void shouldCreateRootFolder() {
		// Given
		when(this.deckFolderRepository.existsByUserIdAndParentIdIsNullAndName(10L, "Trading")).thenReturn(false);
		when(this.deckFolderRepository.save(any(DeckFolderEntity.class))).thenAnswer(inv -> inv.getArgument(0));
		when(this.deckFolderEntityMapper.toModel(any(DeckFolderEntity.class))).thenReturn(
				DeckFolder.builder().id(1L).name("Trading").build());

		// When
		this.service.create(10L, "  Trading  ", null);

		// Then
		final ArgumentCaptor<DeckFolderEntity> captor = ArgumentCaptor.forClass(DeckFolderEntity.class);
		verify(this.deckFolderRepository).save(captor.capture());
		assertThat(captor.getValue().getName()).isEqualTo("Trading");
		assertThat(captor.getValue().getParentId()).isNull();
		assertThat(captor.getValue().getUserId()).isEqualTo(10L);
	}

	@Test
	@DisplayName("Should create a child folder under a root folder")
	void shouldCreateChildFolder() {
		// Given
		final DeckFolderEntity parent = DeckFolderEntity.builder().id(5L).userId(10L).name("Parent").build();
		when(this.deckFolderRepository.findByIdAndUserId(5L, 10L)).thenReturn(Optional.of(parent));
		when(this.deckFolderRepository.existsByUserIdAndParentIdAndName(10L, 5L, "Binder")).thenReturn(false);
		when(this.deckFolderRepository.save(any(DeckFolderEntity.class))).thenAnswer(inv -> inv.getArgument(0));
		when(this.deckFolderEntityMapper.toModel(any(DeckFolderEntity.class)))
			.thenReturn(DeckFolder.builder().id(2L).parentId(5L).name("Binder").build());

		// When
		this.service.create(10L, "Binder", 5L);

		// Then
		final ArgumentCaptor<DeckFolderEntity> captor = ArgumentCaptor.forClass(DeckFolderEntity.class);
		verify(this.deckFolderRepository).save(captor.capture());
		assertThat(captor.getValue().getParentId()).isEqualTo(5L);
	}

	@Test
	@DisplayName("Should reject a third folder level")
	void shouldRejectThirdLevel() {
		// Given
		final DeckFolderEntity child = DeckFolderEntity.builder().id(5L).userId(10L).parentId(1L).name("Child")
			.build();
		when(this.deckFolderRepository.findByIdAndUserId(5L, 10L)).thenReturn(Optional.of(child));

		// When/Then
		assertThatThrownBy(() -> this.service.create(10L, "Grandchild", 5L))
			.isInstanceOf(InvalidFolderDataException.class)
			.hasMessageContaining("two levels");
		verify(this.deckFolderRepository, never()).save(any());
	}

	@Test
	@DisplayName("Should reject a missing or foreign parent folder")
	void shouldRejectUnknownParent() {
		// Given
		when(this.deckFolderRepository.findByIdAndUserId(99L, 10L)).thenReturn(Optional.empty());

		// When/Then
		assertThatThrownBy(() -> this.service.create(10L, "Child", 99L))
			.isInstanceOf(FolderNotFoundException.class);
		verify(this.deckFolderRepository, never()).save(any());
	}

	@Test
	@DisplayName("Should reject an invalid folder name")
	void shouldRejectInvalidName() {
		assertThatThrownBy(() -> this.service.create(10L, "   ", null))
			.isInstanceOf(InvalidFolderDataException.class)
			.hasMessageContaining("between 1 and 100");
		assertThatThrownBy(() -> this.service.create(10L, "x".repeat(101), null))
			.isInstanceOf(InvalidFolderDataException.class)
			.hasMessageContaining("between 1 and 100");
		assertThatThrownBy(() -> this.service.create(10L, null, null))
			.isInstanceOf(InvalidFolderDataException.class)
			.hasMessageContaining("required");
	}

	@Test
	@DisplayName("Should reject a duplicate root folder name")
	void shouldRejectDuplicateRootName() {
		// Given
		when(this.deckFolderRepository.existsByUserIdAndParentIdIsNullAndName(10L, "Trading")).thenReturn(true);

		// When/Then
		assertThatThrownBy(() -> this.service.create(10L, "Trading", null))
			.isInstanceOf(FolderNameConflictException.class);
		verify(this.deckFolderRepository, never()).save(any());
	}

	@Test
	@DisplayName("Should reject a duplicate child folder name")
	void shouldRejectDuplicateChildName() {
		// Given
		final DeckFolderEntity parent = DeckFolderEntity.builder().id(5L).userId(10L).name("Parent").build();
		when(this.deckFolderRepository.findByIdAndUserId(5L, 10L)).thenReturn(Optional.of(parent));
		when(this.deckFolderRepository.existsByUserIdAndParentIdAndName(10L, 5L, "Binder")).thenReturn(true);

		// When/Then
		assertThatThrownBy(() -> this.service.create(10L, "Binder", 5L))
			.isInstanceOf(FolderNameConflictException.class);
	}

	@Test
	@DisplayName("Should rename a folder and keep the same name idempotent")
	void shouldRenameFolder() {
		// Given
		when(this.deckFolderRepository.findByIdAndUserId(1L, 10L)).thenReturn(Optional.of(this.folder));
		when(this.deckFolderRepository.existsByUserIdAndParentIdIsNullAndName(10L, "Trade")).thenReturn(false);
		when(this.deckFolderEntityMapper.toModel(this.folder)).thenReturn(
				DeckFolder.builder().id(1L).name("Trade").build());

		// When
		this.service.rename(10L, 1L, "Trade");

		// Then
		assertThat(this.folder.getName()).isEqualTo("Trade");
		verify(this.deckFolderRepository, never()).save(any());
	}

	@Test
	@DisplayName("Should keep the same name without a conflict check")
	void shouldKeepSameName() {
		// Given
		when(this.deckFolderRepository.findByIdAndUserId(1L, 10L)).thenReturn(Optional.of(this.folder));

		// When
		this.service.rename(10L, 1L, "Trading");

		// Then
		verify(this.deckFolderRepository, never()).existsByUserIdAndParentIdIsNullAndName(anyLong(), anyString());
	}

	@Test
	@DisplayName("Should reject renaming a missing folder")
	void shouldRejectRenamingMissingFolder() {
		when(this.deckFolderRepository.findByIdAndUserId(99L, 10L)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> this.service.rename(10L, 99L, "Name"))
			.isInstanceOf(FolderNotFoundException.class);
	}

	@Test
	@DisplayName("Should reject a duplicate name when renaming")
	void shouldRejectRenameConflict() {
		// Given
		when(this.deckFolderRepository.findByIdAndUserId(1L, 10L)).thenReturn(Optional.of(this.folder));
		when(this.deckFolderRepository.existsByUserIdAndParentIdIsNullAndName(10L, "Other")).thenReturn(true);

		// When/Then
		assertThatThrownBy(() -> this.service.rename(10L, 1L, "Other"))
			.isInstanceOf(FolderNameConflictException.class);
	}

	@Test
	@DisplayName("Should delete an empty folder")
	void shouldDeleteEmptyFolder() {
		// Given
		when(this.deckFolderRepository.findByIdAndUserId(1L, 10L)).thenReturn(Optional.of(this.folder));
		when(this.deckRepository.existsByFolderId(1L)).thenReturn(false);
		when(this.deckFolderRepository.existsByParentId(1L)).thenReturn(false);

		// When
		this.service.delete(10L, 1L);

		// Then
		verify(this.deckFolderRepository).delete(this.folder);
	}

	@Test
	@DisplayName("Should reject deleting a folder with decks")
	void shouldRejectDeletingFolderWithDecks() {
		// Given
		when(this.deckFolderRepository.findByIdAndUserId(1L, 10L)).thenReturn(Optional.of(this.folder));
		when(this.deckRepository.existsByFolderId(1L)).thenReturn(true);

		// When/Then
		assertThatThrownBy(() -> this.service.delete(10L, 1L))
			.isInstanceOf(FolderNotEmptyException.class);
		verify(this.deckFolderRepository, never()).delete(any());
	}

	@Test
	@DisplayName("Should reject deleting a folder with children")
	void shouldRejectDeletingFolderWithChildren() {
		// Given
		when(this.deckFolderRepository.findByIdAndUserId(1L, 10L)).thenReturn(Optional.of(this.folder));
		when(this.deckRepository.existsByFolderId(1L)).thenReturn(false);
		when(this.deckFolderRepository.existsByParentId(1L)).thenReturn(true);

		// When/Then
		assertThatThrownBy(() -> this.service.delete(10L, 1L))
			.isInstanceOf(FolderNotEmptyException.class);
	}

	@Test
	@DisplayName("Should reject deleting a missing folder")
	void shouldRejectDeletingMissingFolder() {
		when(this.deckFolderRepository.findByIdAndUserId(99L, 10L)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> this.service.delete(10L, 99L))
			.isInstanceOf(FolderNotFoundException.class);
	}
}
