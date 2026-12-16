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

}
