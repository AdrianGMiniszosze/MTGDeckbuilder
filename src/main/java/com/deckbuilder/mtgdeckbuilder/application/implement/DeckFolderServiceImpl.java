package com.deckbuilder.mtgdeckbuilder.application.implement;

import com.deckbuilder.mtgdeckbuilder.application.DeckFolderService;
import com.deckbuilder.mtgdeckbuilder.infrastructure.DeckFolderRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.DeckRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.FolderNameConflictException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.FolderNotEmptyException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.FolderNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidFolderDataException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.mapper.DeckFolderEntityMapper;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckFolderEntity;
import com.deckbuilder.mtgdeckbuilder.model.DeckFolder;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class DeckFolderServiceImpl implements DeckFolderService {

	private final DeckFolderRepository deckFolderRepository;
	private final DeckRepository deckRepository;
	private final DeckFolderEntityMapper deckFolderEntityMapper;

	@Override
	@Transactional(readOnly = true)
	public List<DeckFolder> findAll(Long userId) {
		return this.deckFolderRepository.findByUserIdOrderByNameAsc(userId).stream()
			.map(this.deckFolderEntityMapper::toModel)
			.toList();
	}

	@Override
	@Transactional
	public DeckFolder create(Long userId, String name, Long parentId) {
		final String normalized = normalizeName(name);
		if (parentId != null) {
			final DeckFolderEntity parent = this.deckFolderRepository.findByIdAndUserId(parentId, userId)
				.orElseThrow(() -> new FolderNotFoundException(parentId));
			if (parent.getParentId() != null) {
				throw new InvalidFolderDataException("Folders can only have two levels");
			}
		}
		final boolean conflict = parentId == null
				? this.deckFolderRepository.existsByUserIdAndParentIdIsNullAndName(userId, normalized)
				: this.deckFolderRepository.existsByUserIdAndParentIdAndName(userId, parentId, normalized);
		if (conflict) {
			throw new FolderNameConflictException(normalized);
		}

		final DeckFolderEntity entity = DeckFolderEntity.builder()
			.userId(userId)
			.parentId(parentId)
			.name(normalized)
			.build();
		return this.deckFolderEntityMapper.toModel(this.deckFolderRepository.save(entity));
	}

	@Override
	@Transactional
	public DeckFolder rename(Long userId, Long folderId, String name) {
		final DeckFolderEntity folder = this.deckFolderRepository.findByIdAndUserId(folderId, userId)
			.orElseThrow(() -> new FolderNotFoundException(folderId));
		final String normalized = normalizeName(name);
		if (!normalized.equals(folder.getName())) {
			final boolean conflict = folder.getParentId() == null
					? this.deckFolderRepository.existsByUserIdAndParentIdIsNullAndName(userId, normalized)
					: this.deckFolderRepository.existsByUserIdAndParentIdAndName(userId, folder.getParentId(),
							normalized);
			if (conflict) {
				throw new FolderNameConflictException(normalized);
			}
			folder.setName(normalized);
		}
		return this.deckFolderEntityMapper.toModel(folder);
	}

	@Override
	@Transactional
	public void delete(Long userId, Long folderId) {
		final DeckFolderEntity folder = this.deckFolderRepository.findByIdAndUserId(folderId, userId)
			.orElseThrow(() -> new FolderNotFoundException(folderId));
		if (this.deckRepository.existsByFolderId(folderId)
				|| this.deckFolderRepository.existsByParentId(folderId)) {
			throw new FolderNotEmptyException(folderId);
		}
		this.deckFolderRepository.delete(folder);
	}

	private static String normalizeName(String name) {
		if (name == null) {
			throw new InvalidFolderDataException("Folder name is required");
		}
		final String trimmed = name.trim();
		if (trimmed.isEmpty() || trimmed.length() > 100) {
			throw new InvalidFolderDataException("Folder name must be between 1 and 100 characters");
		}
		return trimmed;
	}
}
