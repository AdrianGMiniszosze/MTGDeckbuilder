package com.deckbuilder.mtgdeckbuilder.application;

import com.deckbuilder.mtgdeckbuilder.model.DeckFolder;

import java.util.List;

/**
 * Private deck folders. Every operation is scoped to the authenticated owner;
 * administrators cannot read or change another user's folders.
 */
public interface DeckFolderService {

	List<DeckFolder> findAll(Long userId);

	DeckFolder create(Long userId, String name, Long parentId);

	DeckFolder rename(Long userId, Long folderId, String name);

	void delete(Long userId, Long folderId);
}
