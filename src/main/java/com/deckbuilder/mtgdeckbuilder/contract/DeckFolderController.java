package com.deckbuilder.mtgdeckbuilder.contract;

import com.deckbuilder.apigenerator.openapi.api.FoldersApi;
import com.deckbuilder.apigenerator.openapi.api.model.FolderDTO;
import com.deckbuilder.apigenerator.openapi.api.model.FolderRenameRequestDTO;
import com.deckbuilder.apigenerator.openapi.api.model.FolderRequestDTO;
import com.deckbuilder.mtgdeckbuilder.application.DeckFolderService;
import com.deckbuilder.mtgdeckbuilder.contract.mapper.DeckFolderMapper;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.CurrentActorProvider;
import com.deckbuilder.mtgdeckbuilder.model.Actor;
import com.deckbuilder.mtgdeckbuilder.model.DeckFolder;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@RequiredArgsConstructor
public class DeckFolderController implements FoldersApi {

	private final DeckFolderService deckFolderService;
	private final DeckFolderMapper deckFolderMapper;
	private final CurrentActorProvider currentActorProvider;

	@Override
	public ResponseEntity<List<FolderDTO>> listFolders() {
		final Actor actor = this.currentActorProvider.requireActor();
		return ResponseEntity.ok(this.deckFolderService.findAll(actor.userId()).stream()
			.map(this.deckFolderMapper::toDto)
			.toList());
	}

	@Override
	public ResponseEntity<FolderDTO> createFolder(@Valid FolderRequestDTO folderRequestDTO) {
		final Actor actor = this.currentActorProvider.requireActor();
		final DeckFolder folder = this.deckFolderService.create(actor.userId(), folderRequestDTO.getName(),
				folderRequestDTO.getParent_id() != null ? folderRequestDTO.getParent_id().longValue() : null);
		return ResponseEntity.status(HttpStatus.CREATED).body(this.deckFolderMapper.toDto(folder));
	}

	@Override
	public ResponseEntity<FolderDTO> renameFolder(Integer id, @Valid FolderRenameRequestDTO folderRenameRequestDTO) {
		final Actor actor = this.currentActorProvider.requireActor();
		return ResponseEntity.ok(this.deckFolderMapper.toDto(
				this.deckFolderService.rename(actor.userId(), id.longValue(), folderRenameRequestDTO.getName())));
	}

	@Override
	public ResponseEntity<Void> deleteFolder(Integer id) {
		final Actor actor = this.currentActorProvider.requireActor();
		this.deckFolderService.delete(actor.userId(), id.longValue());
		return ResponseEntity.noContent().build();
	}
}
