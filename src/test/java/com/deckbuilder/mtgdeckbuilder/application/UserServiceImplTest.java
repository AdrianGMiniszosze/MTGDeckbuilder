package com.deckbuilder.mtgdeckbuilder.application;

import com.deckbuilder.mtgdeckbuilder.application.implement.PasswordHasher;
import com.deckbuilder.mtgdeckbuilder.application.implement.RefreshTokenService;
import com.deckbuilder.mtgdeckbuilder.application.implement.UserServiceImpl;
import com.deckbuilder.mtgdeckbuilder.infrastructure.UserRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.AccountActionTokenRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.DuplicateUserException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidAccountActionTokenException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidUserDataException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.LastAdminCannotBeDeletedException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.UserNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.mapper.UserEntityMapper;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.UserEntity;
import com.deckbuilder.mtgdeckbuilder.model.Deck;
import com.deckbuilder.mtgdeckbuilder.model.User;
import com.deckbuilder.mtgdeckbuilder.model.AccountActionPurpose;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("User Service Tests")
class UserServiceImplTest {

	@Mock
	private UserRepository userRepository;

	@Mock
	private AccountActionTokenRepository accountActionTokenRepository;

	@Mock
	private UserEntityMapper userEntityMapper;

	@Mock
	private DeckService deckService;

	@Mock
	private PasswordHasher passwordHasher;

	@Mock
	private RefreshTokenService refreshTokenService;

	@InjectMocks
	private UserServiceImpl userService;

	private UserEntity testUserEntity;
	private User testUser;

	@BeforeEach
	void setUp() {
		this.testUserEntity = new UserEntity();
		this.testUserEntity.setId(1L);
		this.testUserEntity.setName("John Doe");
		this.testUserEntity.setUsername("johndoe");
		this.testUserEntity.setEmail("john@example.com");
		this.testUserEntity.setHashedPassword("hashedPassword123");
		this.testUserEntity.setCountry("USA");
		this.testUserEntity.setCreatedAt(LocalDateTime.now());
		this.testUserEntity.setEmailVerifiedAt(LocalDateTime.now().minusDays(1));

		this.testUser = new User();
		this.testUser.setId(1L);
		this.testUser.setName("John Doe");
		this.testUser.setUsername("johndoe");
		this.testUser.setEmail("john@example.com");
		this.testUser.setHashedPassword("hashedPassword123");
		this.testUser.setCountry("USA");
		this.testUser.setEmailVerifiedAt(this.testUserEntity.getEmailVerifiedAt());
	}

	@Test
	@DisplayName("Should find all users with pagination")
	void shouldFindAllUsers() {
		// Given
		final UserEntity user2 = new UserEntity();
		user2.setId(2L);
		user2.setUsername("janedoe");

		final User userModel2 = new User();
		userModel2.setId(2L);
		userModel2.setUsername("janedoe");

		final Pageable pageable = PageRequest.of(0, 10);
		final Page<UserEntity> entityPage = new PageImpl<>(Arrays.asList(this.testUserEntity, user2));
		when(this.userRepository.findAll(pageable)).thenReturn(entityPage);
		when(this.userEntityMapper.toModelList(anyList())).thenReturn(Arrays.asList(this.testUser, userModel2));

		// When
		final List<User> result = this.userService.findAll(10, 0);

		// Then
		assertThat(result).hasSize(2);
		assertThat(result.get(0).getUsername()).isEqualTo("johndoe");
		assertThat(result.get(1).getUsername()).isEqualTo("janedoe");
		verify(this.userRepository).findAll(any(Pageable.class));
	}

	@Test
	@DisplayName("Should map the stored user for id, username and email lookups")
	void shouldFindUserByIdentity() {
		when(this.userRepository.findById(1L)).thenReturn(Optional.of(this.testUserEntity));
		when(this.userRepository.findByUsernameIgnoreCase("johndoe")).thenReturn(Optional.of(this.testUserEntity));
		when(this.userRepository.findByEmailIgnoreCase("john@example.com")).thenReturn(Optional.of(this.testUserEntity));
		when(this.userEntityMapper.toModel(this.testUserEntity)).thenReturn(this.testUser);

		assertThat(this.userService.findById(1L)).contains(this.testUser);
		assertThat(this.userService.findByUsername("johndoe")).contains(this.testUser);
		assertThat(this.userService.findByEmail("john@example.com")).contains(this.testUser);
	}

	@Test
	@DisplayName("Should normalize email and username lookups and login identifiers")
	void shouldNormalizeLookups() {
		when(this.userRepository.findByEmailIgnoreCase("john@example.com"))
			.thenReturn(Optional.of(this.testUserEntity));
		when(this.userRepository.findByUsernameIgnoreCase("John@Example.COM")).thenReturn(Optional.empty());
		when(this.userEntityMapper.toModel(this.testUserEntity)).thenReturn(this.testUser);

		assertThat(this.userService.findByEmail("  John@Example.COM ")).contains(this.testUser);
		assertThat(this.userService.findByUsernameOrEmail(" John@Example.COM ")).contains(this.testUser);
	}

	@Test
	@DisplayName("Should store a normalized email and a trimmed username")
	void shouldStoreNormalizedIdentityOnCreate() {
		final User submitted = User.builder().name("Jane").username(" Jane ").email("Jane@Example.COM")
			.hashedPassword("secret-password").build();
		when(this.userRepository.existsByUsernameIgnoreCase("Jane")).thenReturn(false);
		when(this.userRepository.existsByEmailIgnoreCase("jane@example.com")).thenReturn(false);
		when(this.userEntityMapper.toEntity(submitted)).thenReturn(new UserEntity());
		when(this.passwordHasher.hash("secret-password")).thenReturn("stored-hash");
		when(this.userRepository.save(any(UserEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));
		when(this.userEntityMapper.toModel(any(UserEntity.class))).thenReturn(submitted);

		this.userService.create(submitted);

		verify(this.userRepository)
			.save(argThat(entity -> "Jane".equals(entity.getUsername())
					&& "jane@example.com".equals(entity.getEmail())));
	}

	@Test
	@DisplayName("Should reject a duplicate email ignoring case")
	void shouldRejectDuplicateEmailIgnoringCase() {
		final User submitted = User.builder().name("Jane").username("jane").email("Jane@Example.COM")
			.hashedPassword("secret-password").build();
		when(this.userRepository.existsByUsernameIgnoreCase("jane")).thenReturn(false);
		when(this.userRepository.existsByEmailIgnoreCase("jane@example.com")).thenReturn(true);

		assertThatThrownBy(() -> this.userService.create(submitted)).isInstanceOf(DuplicateUserException.class);
		verify(this.userRepository, never()).save(any(UserEntity.class));
	}

	@Test
	@DisplayName("Should return empty for missing users and delegate existence checks")
	void shouldReturnEmptyWhenUserIsMissing() {
		when(this.userRepository.findById(999L)).thenReturn(Optional.empty());
		when(this.userRepository.findByUsernameIgnoreCase("nonexistent")).thenReturn(Optional.empty());
		when(this.userRepository.findByEmailIgnoreCase("nonexistent@example.com")).thenReturn(Optional.empty());
		when(this.userRepository.existsByUsernameIgnoreCase("johndoe")).thenReturn(true);
		when(this.userRepository.existsByEmailIgnoreCase("nonexistent@example.com")).thenReturn(false);

		assertThat(this.userService.findById(999L)).isEmpty();
		assertThat(this.userService.findByUsername("nonexistent")).isEmpty();
		assertThat(this.userService.findByEmail("nonexistent@example.com")).isEmpty();
		assertThat(this.userService.existsByUsername("johndoe")).isTrue();
		assertThat(this.userService.existsByEmail("nonexistent@example.com")).isFalse();
		verify(this.userEntityMapper, never()).toModel(any(UserEntity.class));
	}

	@Test
	@DisplayName("Should create new user")
	void shouldCreateUser() {
		// Given
		when(this.userEntityMapper.toEntity(this.testUser)).thenReturn(this.testUserEntity);
		when(this.passwordHasher.hash("hashedPassword123")).thenReturn("$2a$10$stored-hash");
		when(this.userRepository.save(this.testUserEntity)).thenReturn(this.testUserEntity);
		when(this.userEntityMapper.toModel(this.testUserEntity)).thenReturn(this.testUser);

		// When
		final User result = this.userService.create(this.testUser);

		// Then
		assertThat(result).isNotNull();
		assertThat(result.getId()).isEqualTo(1L);
		assertThat(result.getUsername()).isEqualTo("johndoe");
		assertThat(this.testUserEntity.getHashedPassword()).isEqualTo("$2a$10$stored-hash");
		assertThat(this.testUserEntity.getEmailVerifiedAt()).isNotNull();
		verify(this.passwordHasher).hash("hashedPassword123");
		verify(this.userRepository).save(this.testUserEntity);
	}

	@Test
	@DisplayName("Should create a public registration as unverified")
	void shouldCreateUnverifiedUser() {
		when(this.userEntityMapper.toEntity(this.testUser)).thenReturn(this.testUserEntity);
		when(this.passwordHasher.hash("hashedPassword123")).thenReturn("$2a$10$stored-hash");
		when(this.userRepository.save(this.testUserEntity)).thenReturn(this.testUserEntity);
		when(this.userEntityMapper.toModel(this.testUserEntity)).thenReturn(this.testUser);

		this.userService.createUnverified(this.testUser);

		assertThat(this.testUserEntity.getEmailVerifiedAt()).isNull();
		verify(this.userRepository).save(this.testUserEntity);
	}

	@Test
	@DisplayName("Should update existing user")
	void shouldUpdateUser_WhenExists() {
		// Given
		final UserEntity incoming = new UserEntity();
		incoming.setName("John Doe");
		incoming.setUsername("johndoe");
		incoming.setEmail("john@example.com");
		incoming.setHashedPassword("hashedPassword123");
		when(this.userRepository.findById(1L)).thenReturn(Optional.of(this.testUserEntity));
		when(this.userEntityMapper.toEntity(this.testUser)).thenReturn(incoming);
		when(this.passwordHasher.hash("hashedPassword123")).thenReturn("$2a$10$stored-hash");
		when(this.userRepository.save(any(UserEntity.class))).thenReturn(this.testUserEntity);
		when(this.userEntityMapper.toModel(this.testUserEntity)).thenReturn(this.testUser);

		// When
		final User result = this.userService.update(1L, this.testUser);

		// Then
		assertThat(result).isNotNull();
		assertThat(result.getId()).isEqualTo(1L);
		assertThat(result.getUsername()).isEqualTo("johndoe");
		assertThat(incoming.getHashedPassword()).isEqualTo("$2a$10$stored-hash");
		assertThat(incoming.getEmailVerifiedAt()).isEqualTo(this.testUserEntity.getEmailVerifiedAt());
		verify(this.userRepository).findById(1L);
		verify(this.userRepository).save(any(UserEntity.class));
	}

	@Test
	@DisplayName("Should revoke email verification when email changes")
	void shouldUnverifyWhenEmailChanges() {
		final User changedEmail = this.testUser.toBuilder().email("new@example.com").build();
		final UserEntity incoming = new UserEntity();
		incoming.setEmail("new@example.com");
		when(this.userRepository.findById(1L)).thenReturn(Optional.of(this.testUserEntity));
		when(this.userEntityMapper.toEntity(changedEmail)).thenReturn(incoming);
		when(this.userRepository.save(any(UserEntity.class))).thenReturn(incoming);
		when(this.userEntityMapper.toModel(incoming)).thenReturn(changedEmail);

		this.userService.update(1L, changedEmail);

		assertThat(incoming.getEmailVerifiedAt()).isNull();
		verify(this.accountActionTokenRepository).consumeActive(eq(1L),
				eq(AccountActionPurpose.EMAIL_VERIFICATION), any(LocalDateTime.class));
		verify(this.accountActionTokenRepository).consumeActive(eq(1L),
				eq(AccountActionPurpose.PASSWORD_RESET), any(LocalDateTime.class));
		verify(this.refreshTokenService).revokeAllForUser(1L);
	}

	@Test
	@DisplayName("Should hash the new password when the update provides one")
	void shouldHashPassword_WhenUpdateProvidesIt() {
		// Given
		final UserEntity incoming = new UserEntity();
		incoming.setName("John Doe");
		incoming.setUsername("johndoe");
		incoming.setEmail("john@example.com");
		incoming.setHashedPassword("new-secret-123");
		when(this.userRepository.findById(1L)).thenReturn(Optional.of(this.testUserEntity));
		when(this.userEntityMapper.toEntity(this.testUser)).thenReturn(incoming);
		when(this.passwordHasher.hash("new-secret-123")).thenReturn("$2a$10$new-hash");
		when(this.userRepository.save(any(UserEntity.class))).thenReturn(this.testUserEntity);
		when(this.userEntityMapper.toModel(this.testUserEntity)).thenReturn(this.testUser);

		// When
		this.userService.update(1L, this.testUser);

		// Then
		assertThat(incoming.getHashedPassword()).isEqualTo("$2a$10$new-hash");
		verify(this.passwordHasher).hash("new-secret-123");
		verify(this.refreshTokenService).revokeAllForUser(1L);
	}

	@Test
	@DisplayName("Should keep the stored password when the update omits it")
	void shouldKeepPassword_WhenUpdateOmitsIt() {
		// Given
		this.testUser.setRole("ADMIN");
		final UserEntity incoming = new UserEntity();
		incoming.setName("John Doe");
		incoming.setUsername("johndoe");
		incoming.setEmail("john@example.com");
		when(this.userRepository.findById(1L)).thenReturn(Optional.of(this.testUserEntity));
		when(this.userEntityMapper.toEntity(this.testUser)).thenReturn(incoming);
		when(this.userRepository.save(any(UserEntity.class))).thenReturn(this.testUserEntity);
		when(this.userEntityMapper.toModel(this.testUserEntity)).thenReturn(this.testUser);

		// When
		this.userService.update(1L, this.testUser);

		// Then
		assertThat(incoming.getHashedPassword()).isEqualTo("hashedPassword123");
		assertThat(incoming.getRole()).isEqualTo(this.testUserEntity.getRole());
		assertThat(incoming.getIsActive()).isEqualTo(this.testUserEntity.getIsActive());
		assertThat(incoming.getCreatedAt()).isEqualTo(this.testUserEntity.getCreatedAt());
		verify(this.passwordHasher, never()).hash(any());
		verify(this.refreshTokenService, never()).revokeAllForUser(any());
	}

	@Test
	@DisplayName("Should keep the stored password when update sends a blank password")
	void shouldKeepPassword_WhenUpdatePasswordIsBlank() {
		final UserEntity incoming = new UserEntity();
		incoming.setUsername("johndoe");
		incoming.setEmail("john@example.com");
		incoming.setHashedPassword("   ");
		when(this.userRepository.findById(1L)).thenReturn(Optional.of(this.testUserEntity));
		when(this.userEntityMapper.toEntity(this.testUser)).thenReturn(incoming);
		when(this.userRepository.save(any(UserEntity.class))).thenReturn(this.testUserEntity);
		when(this.userEntityMapper.toModel(this.testUserEntity)).thenReturn(this.testUser);

		this.userService.update(1L, this.testUser);

		assertThat(incoming.getHashedPassword()).isEqualTo("hashedPassword123");
		verify(this.passwordHasher, never()).hash(any());
	}

	@Test
	@DisplayName("Should reject creating a user without password")
	void shouldRejectCreate_WithoutPassword() {
		// Given
		this.testUser.setHashedPassword(null);

		// When/Then
		assertThatThrownBy(() -> this.userService.create(this.testUser))
				.isInstanceOf(InvalidUserDataException.class)
				.hasMessageContaining("hashed_password is required");
		verify(this.userRepository, never()).save(any(UserEntity.class));
		verify(this.passwordHasher, never()).hash(any());
	}

	@Test
	@DisplayName("Should reject creating a user with a blank password")
	void shouldRejectCreate_WithBlankPassword() {
		// Given
		this.testUser.setHashedPassword("   ");

		// When/Then
		assertThatThrownBy(() -> this.userService.create(this.testUser))
				.isInstanceOf(InvalidUserDataException.class);
		verify(this.userRepository, never()).save(any(UserEntity.class));
		verify(this.passwordHasher, never()).hash(any());
	}

	@Test
	@DisplayName("Should throw exception when updating non-existent user")
	void shouldThrowException_WhenUpdatingNonExistentUser() {
		// Given
		when(this.userRepository.findById(999L)).thenReturn(Optional.empty());

		// When/Then
		assertThatThrownBy(() -> this.userService.update(999L, this.testUser)).isInstanceOf(UserNotFoundException.class)
				.hasMessageContaining("User not found with id: 999");

		verify(this.userRepository).findById(999L);
		verify(this.userRepository, never()).save(any(UserEntity.class));
	}

	@Test
	@DisplayName("Should delete user by ID")
	void shouldDeleteUserById() {
		final Long userId = 1L;
		this.testUserEntity.setRole("USER");
		when(this.userRepository.findById(userId)).thenReturn(Optional.of(this.testUserEntity));

		this.userService.deleteById(userId);

		verify(this.userRepository).deleteById(userId);
	}

	@Test
	@DisplayName("Should return not found when deleting a missing user")
	void shouldThrowWhenDeletingMissingUser() {
		when(this.userRepository.findById(999L)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> this.userService.deleteById(999L))
				.isInstanceOf(UserNotFoundException.class);

		verify(this.userRepository, never()).deleteById(anyLong());
	}

	@Test
	@DisplayName("Should not delete the last administrator")
	void shouldRejectDeletingLastAdministrator() {
		this.testUserEntity.setRole("ADMIN");
		when(this.userRepository.findById(1L)).thenReturn(Optional.of(this.testUserEntity));

		assertThatThrownBy(() -> this.userService.deleteById(1L))
				.isInstanceOf(LastAdminCannotBeDeletedException.class)
				.hasMessage("Cannot delete the last administrator");

		verify(this.userRepository, never()).deleteById(anyLong());
	}

	@Test
	@DisplayName("Should delete an administrator when another administrator remains")
	void shouldDeleteAdministratorWhenAnotherRemains() {
		this.testUserEntity.setRole("ADMIN");
		final UserEntity otherAdmin = new UserEntity();
		otherAdmin.setId(2L);
		otherAdmin.setRole("ADMIN");
		when(this.userRepository.findById(1L)).thenReturn(Optional.of(this.testUserEntity));
		when(this.userRepository.findAdminsForUpdate()).thenReturn(List.of(this.testUserEntity, otherAdmin));

		this.userService.deleteById(1L);

		verify(this.userRepository).deleteById(1L);
	}

	@Test
	@DisplayName("Should mark an unverified email as verified")
	void shouldVerifyEmail() {
		this.testUserEntity.setEmailVerifiedAt(null);
		when(this.userRepository.findById(1L)).thenReturn(Optional.of(this.testUserEntity));
		when(this.userRepository.save(this.testUserEntity)).thenReturn(this.testUserEntity);
		when(this.userEntityMapper.toModel(this.testUserEntity)).thenReturn(this.testUser);

		this.userService.verifyEmail(1L);

		assertThat(this.testUserEntity.getEmailVerifiedAt()).isNotNull();
		verify(this.userRepository).save(this.testUserEntity);
	}

	@Test
	@DisplayName("Should leave an already verified email unchanged")
	void shouldNotRewriteVerifiedEmail() {
		final LocalDateTime verifiedAt = this.testUserEntity.getEmailVerifiedAt();
		when(this.userRepository.findById(1L)).thenReturn(Optional.of(this.testUserEntity));
		when(this.userEntityMapper.toModel(this.testUserEntity)).thenReturn(this.testUser);

		this.userService.verifyEmail(1L);

		assertThat(this.testUserEntity.getEmailVerifiedAt()).isEqualTo(verifiedAt);
		verify(this.userRepository, never()).save(any(UserEntity.class));
	}

	@Test
	@DisplayName("Should set a password and verify email during recovery")
	void shouldResetPasswordAndVerifyEmail() {
		this.testUserEntity.setEmailVerifiedAt(null);
		when(this.userRepository.findById(1L)).thenReturn(Optional.of(this.testUserEntity));
		when(this.passwordHasher.hash("new-password-123")).thenReturn("$2a$10$new-password-hash");
		when(this.userRepository.save(this.testUserEntity)).thenReturn(this.testUserEntity);
		when(this.userEntityMapper.toModel(this.testUserEntity)).thenReturn(this.testUser);

		this.userService.resetPassword(1L, "new-password-123");

		assertThat(this.testUserEntity.getHashedPassword()).isEqualTo("$2a$10$new-password-hash");
		assertThat(this.testUserEntity.getEmailVerifiedAt()).isNotNull();
	}

	@Test
	@DisplayName("Should keep verification timestamp when resetting an already verified account")
	void shouldKeepEmailVerificationOnPasswordReset() {
		final LocalDateTime verifiedAt = this.testUserEntity.getEmailVerifiedAt();
		when(this.userRepository.findById(1L)).thenReturn(Optional.of(this.testUserEntity));
		when(this.passwordHasher.hash("new-password-123")).thenReturn("$2a$10$new-password-hash");
		when(this.userRepository.save(this.testUserEntity)).thenReturn(this.testUserEntity);
		when(this.userEntityMapper.toModel(this.testUserEntity)).thenReturn(this.testUser);

		this.userService.resetPassword(1L, "new-password-123");

		assertThat(this.testUserEntity.getEmailVerifiedAt()).isEqualTo(verifiedAt);
	}

	@Test
	@DisplayName("Should change the password and revoke refresh sessions")
	void shouldChangePasswordAndRevokeSessions() {
		when(this.userRepository.findById(1L)).thenReturn(Optional.of(this.testUserEntity));
		when(this.passwordHasher.hash("new-password-123")).thenReturn("$2a$10$new-password-hash");
		when(this.userRepository.save(this.testUserEntity)).thenReturn(this.testUserEntity);
		when(this.userEntityMapper.toModel(this.testUserEntity)).thenReturn(this.testUser);

		this.userService.changePassword(1L, "new-password-123");

		assertThat(this.testUserEntity.getHashedPassword()).isEqualTo("$2a$10$new-password-hash");
		assertThat(this.testUserEntity.getEmailVerifiedAt()).isNotNull();
		verify(this.refreshTokenService).revokeAllForUser(1L);
	}

	@Test
	@DisplayName("Should stage an email without touching the verified identity")
	void shouldStageEmailChange() {
		when(this.userRepository.findById(1L)).thenReturn(Optional.of(this.testUserEntity));
		when(this.userRepository.save(this.testUserEntity)).thenReturn(this.testUserEntity);
		when(this.userEntityMapper.toModel(this.testUserEntity)).thenReturn(this.testUser);

		this.userService.stageEmailChange(1L, "new@example.com");

		assertThat(this.testUserEntity.getPendingEmail()).isEqualTo("new@example.com");
		assertThat(this.testUserEntity.getEmail()).isEqualTo("john@example.com");
		assertThat(this.testUserEntity.getEmailVerifiedAt()).isNotNull();
	}

	@Test
	@DisplayName("Should confirm an email change, consume tokens and revoke sessions")
	void shouldConfirmEmailChange() {
		this.testUserEntity.setPendingEmail("new@example.com");
		when(this.userRepository.findById(1L)).thenReturn(Optional.of(this.testUserEntity));
		when(this.userRepository.existsByEmailIgnoreCaseAndIdNot("new@example.com", 1L)).thenReturn(false);
		when(this.userRepository.save(this.testUserEntity)).thenReturn(this.testUserEntity);
		when(this.userEntityMapper.toModel(this.testUserEntity)).thenReturn(this.testUser);

		this.userService.confirmEmailChange(1L, "new@example.com");

		assertThat(this.testUserEntity.getEmail()).isEqualTo("new@example.com");
		assertThat(this.testUserEntity.getPendingEmail()).isNull();
		assertThat(this.testUserEntity.getEmailVerifiedAt()).isNotNull();
		verify(this.accountActionTokenRepository).consumeActive(eq(1L),
				eq(AccountActionPurpose.EMAIL_CHANGE), any(LocalDateTime.class));
		verify(this.refreshTokenService).revokeAllForUser(1L);
	}

	@Test
	@DisplayName("Should reject a confirmation that does not match the pending email")
	void shouldRejectMismatchedEmailConfirmation() {
		this.testUserEntity.setPendingEmail("new@example.com");
		when(this.userRepository.findById(1L)).thenReturn(Optional.of(this.testUserEntity));

		assertThatThrownBy(() -> this.userService.confirmEmailChange(1L, "other@example.com"))
				.isInstanceOf(InvalidAccountActionTokenException.class);
		assertThatThrownBy(() -> this.userService.confirmEmailChange(1L, null))
				.isInstanceOf(InvalidAccountActionTokenException.class);
		verify(this.userRepository, never()).save(any(UserEntity.class));
	}

	@Test
	@DisplayName("Should reject a confirmation when another account took the email")
	void shouldRejectEmailConfirmationWhenTaken() {
		this.testUserEntity.setPendingEmail("new@example.com");
		when(this.userRepository.findById(1L)).thenReturn(Optional.of(this.testUserEntity));
		when(this.userRepository.existsByEmailIgnoreCaseAndIdNot("new@example.com", 1L)).thenReturn(true);

		assertThatThrownBy(() -> this.userService.confirmEmailChange(1L, "new@example.com"))
				.isInstanceOf(DuplicateUserException.class);
		verify(this.userRepository, never()).save(any(UserEntity.class));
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

		when(this.deckService.findByUserId(1L, 10, 0)).thenReturn(Arrays.asList(deck1, deck2));

		// When
		final List<Deck> result = this.userService.getUserDecks(1L, 10, 0);

		// Then
		assertThat(result).hasSize(2);
		assertThat(result.get(0).getName()).isEqualTo("Blue Control");
		assertThat(result.get(1).getName()).isEqualTo("Red Aggro");
		verify(this.deckService).findByUserId(1L, 10, 0);
	}

	@Test
	@DisplayName("Should resolve an identifier as username first")
	void shouldResolveIdentifierAsUsername() {
		// Given
		when(this.userRepository.findByUsernameIgnoreCase("johndoe")).thenReturn(Optional.of(this.testUserEntity));
		when(this.userEntityMapper.toModel(this.testUserEntity)).thenReturn(this.testUser);

		// When
		final Optional<User> result = this.userService.findByUsernameOrEmail("johndoe");

		// Then
		assertThat(result).contains(this.testUser);
	}

	@Test
	@DisplayName("Should resolve an identifier as email when the username is unknown")
	void shouldResolveIdentifierAsEmail() {
		// Given
		when(this.userRepository.findByUsernameIgnoreCase("john@example.com")).thenReturn(Optional.empty());
		when(this.userRepository.findByEmailIgnoreCase("john@example.com")).thenReturn(Optional.of(this.testUserEntity));
		when(this.userEntityMapper.toModel(this.testUserEntity)).thenReturn(this.testUser);

		// When
		final Optional<User> result = this.userService.findByUsernameOrEmail("john@example.com");

		// Then
		assertThat(result).contains(this.testUser);
	}

	@Test
	@DisplayName("Should reject a duplicate username on creation")
	void shouldRejectDuplicateUsernameOnCreate() {
		// Given
		when(this.userRepository.existsByUsernameIgnoreCase("johndoe")).thenReturn(true);

		// When/Then
		assertThatThrownBy(() -> this.userService.create(this.testUser))
			.isInstanceOf(DuplicateUserException.class);
		verify(this.userRepository, never()).save(any(UserEntity.class));
	}

	@Test
	@DisplayName("Should reject a duplicate email on creation")
	void shouldRejectDuplicateEmailOnCreate() {
		// Given
		when(this.userRepository.existsByUsernameIgnoreCase("johndoe")).thenReturn(false);
		when(this.userRepository.existsByEmailIgnoreCase("john@example.com")).thenReturn(true);

		// When/Then
		assertThatThrownBy(() -> this.userService.create(this.testUser))
			.isInstanceOf(DuplicateUserException.class);
		verify(this.userRepository, never()).save(any(UserEntity.class));
	}

	@Test
	@DisplayName("Should reject a duplicate username on update")
	void shouldRejectDuplicateUsernameOnUpdate() {
		// Given
		when(this.userRepository.findById(1L)).thenReturn(Optional.of(this.testUserEntity));
		when(this.userRepository.existsByUsernameIgnoreCaseAndIdNot("johndoe", 1L)).thenReturn(true);

		// When/Then
		assertThatThrownBy(() -> this.userService.update(1L, this.testUser))
			.isInstanceOf(DuplicateUserException.class);
		verify(this.userRepository, never()).save(any(UserEntity.class));
	}

	@Test
	@DisplayName("Should reject a duplicate email on update")
	void shouldRejectDuplicateEmailOnUpdate() {
		// Given
		when(this.userRepository.findById(1L)).thenReturn(Optional.of(this.testUserEntity));
		when(this.userRepository.existsByUsernameIgnoreCaseAndIdNot("johndoe", 1L)).thenReturn(false);
		when(this.userRepository.existsByEmailIgnoreCaseAndIdNot("john@example.com", 1L)).thenReturn(true);

		// When/Then
		assertThatThrownBy(() -> this.userService.update(1L, this.testUser))
			.isInstanceOf(DuplicateUserException.class);
		verify(this.userRepository, never()).save(any(UserEntity.class));
	}

	@Test
	@DisplayName("Should stamp the last login")
	void shouldRecordLogin() {
		// Given
		when(this.userRepository.findById(1L)).thenReturn(Optional.of(this.testUserEntity));
		when(this.userRepository.save(this.testUserEntity)).thenReturn(this.testUserEntity);
		when(this.userEntityMapper.toModel(this.testUserEntity)).thenReturn(this.testUser);

		// When
		final User result = this.userService.recordLogin(1L);

		// Then
		assertThat(this.testUserEntity.getLastLogin()).isNotNull();
		assertThat(result).isEqualTo(this.testUser);
	}

	@Test
	@DisplayName("Should fail to stamp a login for an unknown user")
	void shouldRejectRecordLoginForUnknownUser() {
		// Given
		when(this.userRepository.findById(99L)).thenReturn(Optional.empty());

		// When/Then
		assertThatThrownBy(() -> this.userService.recordLogin(99L)).isInstanceOf(UserNotFoundException.class);
	}

	@Test
	@DisplayName("Should treat null and blank identity lookups as empty")
	void shouldTreatBlankIdentityLookupsAsEmpty() {
		when(this.userRepository.findByUsernameIgnoreCase(null)).thenReturn(Optional.empty());

		assertThat(this.userService.findByUsername(null)).isEmpty();
		assertThat(this.userService.findByUsername(" ")).isEmpty();
		assertThat(this.userService.findByUsernameOrEmail(null)).isEmpty();
		assertThat(this.userService.findByUsernameOrEmail(" ")).isEmpty();
		assertThat(this.userService.findByEmail(null)).isEmpty();
		assertThat(this.userService.findByEmail(" ")).isEmpty();
	}

	@Test
	@DisplayName("Should reject every account mutation for an unknown user")
	void shouldRejectAccountMutationsForUnknownUser() {
		when(this.userRepository.findById(99L)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> this.userService.verifyEmail(99L)).isInstanceOf(UserNotFoundException.class);
		assertThatThrownBy(() -> this.userService.resetPassword(99L, "new-secret-123"))
			.isInstanceOf(UserNotFoundException.class);
		assertThatThrownBy(() -> this.userService.changePassword(99L, "new-secret-123"))
			.isInstanceOf(UserNotFoundException.class);
		assertThatThrownBy(() -> this.userService.stageEmailChange(99L, "new@example.com"))
			.isInstanceOf(UserNotFoundException.class);
		assertThatThrownBy(() -> this.userService.confirmEmailChange(99L, "new@example.com"))
			.isInstanceOf(UserNotFoundException.class);
	}
}
