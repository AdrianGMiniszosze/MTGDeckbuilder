package com.deckbuilder.mtgdeckbuilder.infrastructure;

import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckFolderEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface DeckFolderRepository extends JpaRepository<DeckFolderEntity, Long> {

	List<DeckFolderEntity> findByUserIdOrderByNameAsc(Long userId);

	Optional<DeckFolderEntity> findByIdAndUserId(Long id, Long userId);

	boolean existsByUserIdAndParentIdIsNullAndName(Long userId, String name);

	boolean existsByUserIdAndParentIdAndName(Long userId, Long parentId, String name);

	boolean existsByParentId(Long parentId);
}
