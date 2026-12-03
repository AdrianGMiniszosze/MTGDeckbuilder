package com.deckbuilder.mtgdeckbuilder.contract;

import com.deckbuilder.apigenerator.openapi.api.UsersApi;
import com.deckbuilder.apigenerator.openapi.api.model.CompleteDeckDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckListResponseDTO;
import com.deckbuilder.apigenerator.openapi.api.model.PageInfoDTO;
import com.deckbuilder.apigenerator.openapi.api.model.UserDTO;
import com.deckbuilder.mtgdeckbuilder.application.UserService;
import com.deckbuilder.mtgdeckbuilder.application.implement.DeckAccessPolicy;
import com.deckbuilder.mtgdeckbuilder.contract.mapper.DeckMapper;
import com.deckbuilder.mtgdeckbuilder.contract.mapper.UserMapper;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.UserNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.CurrentActorProvider;
import com.deckbuilder.mtgdeckbuilder.model.Actor;
import com.deckbuilder.mtgdeckbuilder.model.DeckListResult;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class UserController implements UsersApi {
	private final UserService userService;
	private final UserMapper userMapper;
	private final DeckMapper deckMapper;
	private final CurrentActorProvider currentActorProvider;
	private final DeckAccessPolicy deckAccessPolicy;

	@Override
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<List<UserDTO>> listUsers(Integer pagesize, Integer pagenumber) {
		final var users = this.userService.findAll(pagesize != null ? pagesize : 20,
				pagenumber != null ? pagenumber : 0);
		return ResponseEntity.ok(this.userMapper.toUserDTOs(users));
	}

	@Override
	public ResponseEntity<UserDTO> getUserById(Integer id) {
		final Actor actor = this.currentActorProvider.requireActor();
		this.deckAccessPolicy.requireSelfOrAdmin(id.longValue(), actor);
		final var user = this.userService.findById(id.longValue())
				.orElseThrow(() -> new UserNotFoundException(id.longValue()));
		return ResponseEntity.ok(this.userMapper.toUserDTO(user));
	}

	@Override
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<UserDTO> createUser(@Valid UserDTO userDTO) {
		final var user = this.userMapper.toUser(userDTO);
		final var created = this.userService.create(user);
		return ResponseEntity.status(HttpStatus.CREATED).body(this.userMapper.toUserDTO(created));
	}

	@Override
	public ResponseEntity<UserDTO> updateUser(Integer id, @Valid UserDTO userDTO) {
		final Actor actor = this.currentActorProvider.requireActor();
		this.deckAccessPolicy.requireSelfOrAdmin(id.longValue(), actor);
		final var user = this.userMapper.toUser(userDTO);
		final var updated = this.userService.update(id.longValue(), user);
		return ResponseEntity.ok(this.userMapper.toUserDTO(updated));
	}

	@Override
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<Void> deleteUser(Integer id) {
		this.userService.deleteById(id.longValue());
		return ResponseEntity.noContent().build();
	}

	@Override
	public ResponseEntity<DeckListResponseDTO> getUserDecks(Integer id,
			@RequestParam(name = "pagesize", required = false) Integer pagesize,
			@RequestParam(name = "pagenumber", required = false) Integer pagenumber) {
		final Actor actor = this.currentActorProvider.requireActor();
		this.deckAccessPolicy.requireSelfOrAdmin(id.longValue(), actor);
		final int size = pagesize != null ? pagesize : 20;
		final int pageNumber = pagenumber != null ? pagenumber : 0;
		final DeckListResult result = this.userService.getUserDecksPage(id.longValue(), size, pageNumber);
		final int totalPages = size <= 0 ? 0 : (int) Math.ceil((double) result.getTotalCount() / size);
		return ResponseEntity.ok(DeckListResponseDTO.builder()
			.decks(this.deckMapper.toCompleteDecksDTO(result.getDecks()))
			.total_count(result.getTotalCount())
			.page_info(PageInfoDTO.builder()
				.current_page(pageNumber)
				.page_size(size)
				.total_pages(totalPages)
				.has_next_page((pageNumber + 1) * size < result.getTotalCount())
				.has_previous_page(pageNumber > 0)
				.build())
			.build());
	}
}
