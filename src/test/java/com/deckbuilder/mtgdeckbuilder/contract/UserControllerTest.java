package com.deckbuilder.mtgdeckbuilder.contract;

import com.deckbuilder.apigenerator.openapi.api.model.CompleteDeckDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckListResponseDTO;
import com.deckbuilder.apigenerator.openapi.api.model.UserDTO;
import com.deckbuilder.mtgdeckbuilder.application.UserService;
import com.deckbuilder.mtgdeckbuilder.application.implement.AccountLifecycleService;
import com.deckbuilder.mtgdeckbuilder.application.implement.DeckAccessPolicy;
import com.deckbuilder.mtgdeckbuilder.contract.mapper.DeckMapper;
import com.deckbuilder.mtgdeckbuilder.contract.mapper.UserMapper;
import com.deckbuilder.mtgdeckbuilder.infrastructure.config.PaginationConfig;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidUserDataException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.UserNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.CurrentActorProvider;
import com.deckbuilder.mtgdeckbuilder.model.Actor;
import com.deckbuilder.mtgdeckbuilder.model.Deck;
import com.deckbuilder.mtgdeckbuilder.model.DeckListResult;
import com.deckbuilder.mtgdeckbuilder.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("User Controller Tests")
class UserControllerTest {

	@Mock
	private UserService userService;

	@Mock
	private UserMapper userMapper;

	@Mock
	private DeckMapper deckMapper;

	@Mock
	private CurrentActorProvider currentActorProvider;

	@Mock
	private DeckAccessPolicy deckAccessPolicy;

	@Mock
	private AccountLifecycleService accountLifecycleService;

	@Spy
	private PaginationConfig paginationConfig = new PaginationConfig();

	@InjectMocks
	private UserController userController;

	private static final Actor ACTOR = new Actor(1L, "johndoe", false);

	private User testUser;
	private UserDTO testUserDTO;

	@BeforeEach
	void setUp() {
		this.testUser = new User();
		this.testUser.setId(1L);
		this.testUser.setName("John Doe");
		this.testUser.setUsername("johndoe");
		this.testUser.setEmail("john@example.com");

		this.testUserDTO = UserDTO.builder().id(1).name("John Doe").username("johndoe").email("john@example.com")
				.country("USA").build();
	}

	@Test
	@DisplayName("Should list all users with pagination")
	void shouldListAllUsers() {
		// Given
		final User user2 = new User();
		user2.setId(2L);
		user2.setUsername("janedoe");

		final UserDTO userDTO2 = UserDTO.builder().id(2).name("Jane Doe").username("janedoe").email("jane@example.com")
				.country("USA").build();

		final List<User> users = Arrays.asList(this.testUser, user2);
		final List<UserDTO> userDTOs = Arrays.asList(this.testUserDTO, userDTO2);

		when(this.userService.findAll(20, 0)).thenReturn(users);
		when(this.userMapper.toUserDTOs(users)).thenReturn(userDTOs);

		// When
		final ResponseEntity<List<UserDTO>> response = this.userController.listUsers(20, 0);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody()).hasSize(2);
		assertThat(response.getBody().getFirst().getUsername()).isEqualTo("johndoe");
		verify(this.userService).findAll(20, 0);
	}

	@Test
	@DisplayName("Should get user by ID when it exists")
	void shouldGetUserById_WhenExists() {
		// Given
		when(this.userService.findById(1L)).thenReturn(Optional.of(this.testUser));
		when(this.userMapper.toUserDTO(this.testUser)).thenReturn(this.testUserDTO);

		// When
		final ResponseEntity<UserDTO> response = this.userController.getUserById(1);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody()).isNotNull();
		assertThat(response.getBody().getId()).isEqualTo(1);
		assertThat(response.getBody().getUsername()).isEqualTo("johndoe");
		verify(this.userService).findById(1L);
	}

	@Test
	@DisplayName("Should throw exception when user not found")
	void shouldReturn404_WhenUserNotFound() {
		// When/Then
		assertThatThrownBy(() -> this.userController.getUserById(999)).isInstanceOf(UserNotFoundException.class)
				.hasMessageContaining("User not found with id: 999");

		verify(this.userService).findById(999L);
	}

	@Test
	@DisplayName("Should create new user")
	void shouldCreateUser() {
		// Given
		when(this.userMapper.toUser(this.testUserDTO)).thenReturn(this.testUser);
		when(this.userService.create(this.testUser)).thenReturn(this.testUser);
		when(this.userMapper.toUserDTO(this.testUser)).thenReturn(this.testUserDTO);

		// When
		final ResponseEntity<UserDTO> response = this.userController.createUser(this.testUserDTO);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		assertThat(response.getBody()).isNotNull();
		assertThat(response.getBody().getUsername()).isEqualTo("johndoe");
		verify(this.userService).create(this.testUser);
	}

	@Test
	@DisplayName("Should update existing user")
	void shouldUpdateUser() {
		// Given
		when(this.currentActorProvider.requireActor()).thenReturn(ACTOR);
		when(this.userService.findById(1L)).thenReturn(Optional.of(this.testUser));
		when(this.userMapper.toUser(this.testUserDTO)).thenReturn(this.testUser);
		when(this.userService.update(1L, this.testUser)).thenReturn(this.testUser);
		when(this.userMapper.toUserDTO(this.testUser)).thenReturn(this.testUserDTO);

		// When
		final ResponseEntity<UserDTO> response = this.userController.updateUser(1, this.testUserDTO);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody()).isNotNull();
		assertThat(response.getBody().getUsername()).isEqualTo("johndoe");
		verify(this.userService).update(1L, this.testUser);
	}

	@Test
	@DisplayName("Should refuse a self password change through the generic update")
	void shouldRefuseSelfPasswordChange() {
		when(this.currentActorProvider.requireActor()).thenReturn(ACTOR);
		final UserDTO dto = UserDTO.builder().id(1).name("John Doe").username("johndoe")
				.email("john@example.com").country("USA").hashed_password("new-secret-123").build();
		when(this.userService.findById(1L)).thenReturn(Optional.of(this.testUser));

		assertThatThrownBy(() -> this.userController.updateUser(1, dto))
				.isInstanceOf(InvalidUserDataException.class)
				.hasMessageContaining("/auth/password");
		verify(this.userService, never()).update(any(), any());
	}

	@Test
	@DisplayName("Should refuse a self email change through the generic update")
	void shouldRefuseSelfEmailChange() {
		when(this.currentActorProvider.requireActor()).thenReturn(ACTOR);
		final UserDTO dto = UserDTO.builder().id(1).name("John Doe").username("johndoe")
				.email("new@example.com").country("USA").build();
		when(this.userService.findById(1L)).thenReturn(Optional.of(this.testUser));

		assertThatThrownBy(() -> this.userController.updateUser(1, dto))
				.isInstanceOf(InvalidUserDataException.class)
				.hasMessageContaining("/auth/email");
		verify(this.userService, never()).update(any(), any());
	}

	@Test
	@DisplayName("Should send verification after an administrative email change")
	void shouldSendVerificationAfterAdminEmailChange() {
		when(this.currentActorProvider.requireActor()).thenReturn(new Actor(9L, "root", true));
		final User changed = this.testUser.toBuilder().id(2L).email("new@example.com").build();
		final UserDTO changedDto = UserDTO.builder().id(2).name("John Doe").username("johndoe")
				.email("new@example.com").country("USA").build();
		when(this.userService.findById(2L)).thenReturn(Optional.of(this.testUser.toBuilder().id(2L).build()));
		when(this.userMapper.toUser(changedDto)).thenReturn(changed);
		when(this.userService.update(2L, changed)).thenReturn(changed);
		when(this.userMapper.toUserDTO(changed)).thenReturn(changedDto);

		final ResponseEntity<UserDTO> response = this.userController.updateUser(2, changedDto);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		verify(this.accountLifecycleService).resendVerification("new@example.com");
	}

	@Test
	@DisplayName("Should delete user by ID")
	void shouldDeleteUser() {
		// When
		final ResponseEntity<Void> response = this.userController.deleteUser(1);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
		assertThat(response.getBody()).isNull();
		verify(this.userService).deleteById(1L);
	}

	@Test
	@DisplayName("Should get user decks")
	void shouldGetUserDecks() {
		// Given
		final Deck deck1 = new Deck();
		deck1.setId(1L);
		deck1.setName("Blue Control");

		final Deck deck2 = new Deck();
		deck2.setId(2L);
		deck2.setName("Red Aggro");

		final CompleteDeckDTO deckDTO1 = CompleteDeckDTO.builder().id(1).deck_name("Blue Control").user_id(1).build();

		final CompleteDeckDTO deckDTO2 = CompleteDeckDTO.builder().id(2).deck_name("Red Aggro").user_id(1).build();

		when(this.userService.getUserDecksPage(1L, 20, 0))
				.thenReturn(DeckListResult.of(Arrays.asList(deck1, deck2), 2));
		when(this.deckMapper.toCompleteDecksDTO(anyList())).thenReturn(Arrays.asList(deckDTO1, deckDTO2));

		// When
		final ResponseEntity<DeckListResponseDTO> response = this.userController.getUserDecks(1, 20, 0);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody().getDecks()).hasSize(2);
		assertThat(response.getBody().getDecks().get(0).getDeck_name()).isEqualTo("Blue Control");
		assertThat(response.getBody().getDecks().get(1).getDeck_name()).isEqualTo("Red Aggro");
		assertThat(response.getBody().getTotal_count()).isEqualTo(2);
		verify(this.userService).getUserDecksPage(1L, 20, 0);
	}

	@Test
	@DisplayName("Should use default pagination when parameters are null")
	void shouldUseDefaultPagination_WhenParametersAreNull() {
		// Given
		when(this.userService.findAll(20, 0)).thenReturn(Collections.singletonList(this.testUser));
		when(this.userMapper.toUserDTOs(anyList())).thenReturn(Collections.singletonList(this.testUserDTO));

		// When
		final ResponseEntity<List<UserDTO>> response = this.userController.listUsers(null, null);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		verify(this.userService).findAll(20, 0);
	}

	@Test
	@DisplayName("Should use default pagination for getUserDecks when parameters are null")
	void shouldUseDefaultPaginationForDecks_WhenParametersAreNull() {
		// Given
		final Deck deck = new Deck();
		deck.setId(1L);

		final CompleteDeckDTO deckDTO = CompleteDeckDTO.builder().id(1).deck_name("Test Deck").user_id(1).build();

		when(this.userService.getUserDecksPage(1L, 20, 0))
				.thenReturn(DeckListResult.of(List.of(deck), 1));
		when(this.deckMapper.toCompleteDecksDTO(anyList())).thenReturn(Collections.singletonList(deckDTO));

		// When
		final ResponseEntity<DeckListResponseDTO> response = this.userController.getUserDecks(1, null, null);

		// Then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody().getDecks()).hasSize(1);
		verify(this.userService).getUserDecksPage(1L, 20, 0);
	}
}
