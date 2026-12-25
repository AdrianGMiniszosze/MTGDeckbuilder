package com.deckbuilder.mtgdeckbuilder.application.implement;

import com.deckbuilder.mtgdeckbuilder.application.DeckService;
import com.deckbuilder.mtgdeckbuilder.application.UserService;
import com.deckbuilder.mtgdeckbuilder.infrastructure.AccountActionTokenRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.UserRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.DuplicateUserException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidAccountActionTokenException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidUserDataException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.LastAdminCannotBeDeletedException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.UserNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.mapper.UserEntityMapper;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.UserEntity;
import com.deckbuilder.mtgdeckbuilder.model.Deck;
import com.deckbuilder.mtgdeckbuilder.model.DeckListResult;
import com.deckbuilder.mtgdeckbuilder.model.AccountActionPurpose;
import com.deckbuilder.mtgdeckbuilder.model.User;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {
	private final UserRepository userRepository;
	private final AccountActionTokenRepository accountActionTokenRepository;
	private final UserEntityMapper userEntityMapper;
	private final DeckService deckService;
	private final PasswordHasher passwordHasher;
	private final RefreshTokenService refreshTokenService;

	@Override
	public List<User> findAll(int pageSize, int pageNumber) {
		final Pageable pageable = PageRequest.of(pageNumber, pageSize);
		return this.userEntityMapper.toModelList(this.userRepository.findAll(pageable).getContent());
	}

	@Override
	public Optional<User> findById(Long id) {
		return this.userRepository.findById(id).map(this.userEntityMapper::toModel);
	}

	@Override
	public Optional<User> findByUsername(String username) {
		return this.userRepository.findByUsernameIgnoreCase(normalizeUsername(username))
			.map(this.userEntityMapper::toModel);
	}

	@Override
	public Optional<User> findByUsernameOrEmail(String identifier) {
		final String value = normalizeUsername(identifier);
		if (value == null || value.isEmpty()) {
			return Optional.empty();
		}
		return this.userRepository.findByUsernameIgnoreCase(value)
			.or(() -> this.userRepository.findByEmailIgnoreCase(normalizeEmail(value)))
			.map(this.userEntityMapper::toModel);
	}

	@Override
	public Optional<User> findByEmail(String email) {
		final String normalized = normalizeEmail(email);
		if (normalized == null || normalized.isEmpty()) {
			return Optional.empty();
		}
		return this.userRepository.findByEmailIgnoreCase(normalized).map(this.userEntityMapper::toModel);
	}

	@Override
	@Transactional
	public User create(User user) {
		return createUser(user, true);
	}

	@Override
	@Transactional
	public User createUnverified(User user) {
		return createUser(user, false);
	}

	private User createUser(User user, boolean emailVerified) {
		if (user.getHashedPassword() == null || user.getHashedPassword().isBlank()) {
			throw new InvalidUserDataException("hashed_password is required to create a user");
		}
		final String username = normalizeUsername(user.getUsername());
		final String email = normalizeEmail(user.getEmail());
		if (this.userRepository.existsByUsernameIgnoreCase(username)) {
			throw new DuplicateUserException("username", username);
		}
		if (this.userRepository.existsByEmailIgnoreCase(email)) {
			throw new DuplicateUserException("email", email);
		}
		UserEntity entity = this.userEntityMapper.toEntity(user);
		entity.setUsername(username);
		entity.setEmail(email);
		entity.setHashedPassword(this.passwordHasher.hash(user.getHashedPassword()));
		entity.setRole("USER");
		entity.setIsActive(true);
		entity.setEmailVerifiedAt(emailVerified ? LocalDateTime.now() : null);
		entity = this.userRepository.save(entity);
		return this.userEntityMapper.toModel(entity);
	}

	@Override
	@Transactional
	public User update(Long id, User user) {
		final UserEntity existing = this.userRepository.findById(id)
				.orElseThrow(() -> new UserNotFoundException(id));
		final String username = normalizeUsername(user.getUsername());
		final String email = normalizeEmail(user.getEmail());
		if (this.userRepository.existsByUsernameIgnoreCaseAndIdNot(username, id)) {
			throw new DuplicateUserException("username", username);
		}
		if (this.userRepository.existsByEmailIgnoreCaseAndIdNot(email, id)) {
			throw new DuplicateUserException("email", email);
		}
		UserEntity entity = this.userEntityMapper.toEntity(user);
		entity.setId(id);
		entity.setUsername(username);
		entity.setEmail(email);
		final boolean passwordChanged = entity.getHashedPassword() != null
				&& !entity.getHashedPassword().isBlank();
		if (!passwordChanged) {
			entity.setHashedPassword(existing.getHashedPassword());
		} else {
			entity.setHashedPassword(this.passwordHasher.hash(entity.getHashedPassword()));
		}
		entity.setRole(existing.getRole());
		entity.setIsActive(existing.getIsActive());
		entity.setLastLogin(existing.getLastLogin());
		entity.setCreatedAt(existing.getCreatedAt());
		final boolean emailChanged = !Objects.equals(existing.getEmail(), entity.getEmail());
		entity.setEmailVerifiedAt(!emailChanged
				? existing.getEmailVerifiedAt()
				: null);
		// Direct email changes are administrative. Clear any pending opt-in so
		// an older confirmation link cannot overwrite the new identity.
		entity.setPendingEmail(emailChanged ? null : existing.getPendingEmail());
		if (emailChanged) {
			consumeActionTokens(id);
		}
		entity = this.userRepository.save(entity);
		if (emailChanged || passwordChanged) {
			this.refreshTokenService.revokeAllForUser(id);
		}
		return this.userEntityMapper.toModel(entity);
	}

	@Override
	@Transactional
	public User recordLogin(Long id) {
		final UserEntity entity = this.userRepository.findById(id)
				.orElseThrow(() -> new UserNotFoundException(id));
		entity.setLastLogin(LocalDateTime.now());
		return this.userEntityMapper.toModel(this.userRepository.save(entity));
	}

	@Override
	@Transactional
	public User verifyEmail(Long id) {
		final UserEntity entity = this.userRepository.findById(id)
				.orElseThrow(() -> new UserNotFoundException(id));
		if (entity.getEmailVerifiedAt() == null) {
			entity.setEmailVerifiedAt(LocalDateTime.now());
			this.userRepository.save(entity);
		}
		return this.userEntityMapper.toModel(entity);
	}

	@Override
	@Transactional
	public User resetPassword(Long id, String rawPassword) {
		final UserEntity entity = this.userRepository.findById(id)
				.orElseThrow(() -> new UserNotFoundException(id));
		entity.setHashedPassword(this.passwordHasher.hash(rawPassword));
		if (entity.getEmailVerifiedAt() == null) {
			entity.setEmailVerifiedAt(LocalDateTime.now());
		}
		return this.userEntityMapper.toModel(this.userRepository.save(entity));
	}

	@Override
	@Transactional
	public User changePassword(Long id, String rawPassword) {
		final UserEntity entity = this.userRepository.findById(id)
				.orElseThrow(() -> new UserNotFoundException(id));
		entity.setHashedPassword(this.passwordHasher.hash(rawPassword));
		final User updated = this.userEntityMapper.toModel(this.userRepository.save(entity));
		this.refreshTokenService.revokeAllForUser(id);
		return updated;
	}

	@Override
	@Transactional
	public User stageEmailChange(Long id, String newEmail) {
		final UserEntity entity = this.userRepository.findById(id)
				.orElseThrow(() -> new UserNotFoundException(id));
		entity.setPendingEmail(normalizeEmail(newEmail));
		return this.userEntityMapper.toModel(this.userRepository.save(entity));
	}

	@Override
	@Transactional
	public User confirmEmailChange(Long id, String newEmail) {
		final UserEntity entity = this.userRepository.findById(id)
				.orElseThrow(() -> new UserNotFoundException(id));
		final String email = normalizeEmail(newEmail);
		if (email == null || !email.equals(entity.getPendingEmail())) {
			throw new InvalidAccountActionTokenException();
		}
		if (this.userRepository.existsByEmailIgnoreCaseAndIdNot(email, id)) {
			throw new DuplicateUserException("email", email);
		}
		entity.setEmail(email);
		entity.setPendingEmail(null);
		entity.setEmailVerifiedAt(LocalDateTime.now());
		consumeActionTokens(id);
		final User updated = this.userEntityMapper.toModel(this.userRepository.save(entity));
		this.refreshTokenService.revokeAllForUser(id);
		return updated;
	}

	private void consumeActionTokens(Long id) {
		final LocalDateTime now = LocalDateTime.now();
		for (AccountActionPurpose purpose : AccountActionPurpose.values()) {
			this.accountActionTokenRepository.consumeActive(id, purpose, now);
		}
	}

	@Override
	@Transactional
	public void deleteById(Long id) {
		final UserEntity user = this.userRepository.findById(id)
				.orElseThrow(() -> new UserNotFoundException(id));
		if ("ADMIN".equals(user.getRole()) && this.userRepository.findAdminsForUpdate().size() <= 1) {
			throw new LastAdminCannotBeDeletedException();
		}
		this.userRepository.deleteById(id);
	}

	public boolean existsByUsername(String username) {
		return this.userRepository.existsByUsernameIgnoreCase(normalizeUsername(username));
	}

	@Override
	public boolean existsByEmail(String email) {
		return this.userRepository.existsByEmailIgnoreCase(normalizeEmail(email));
	}

	private static String normalizeEmail(String email) {
		return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
	}

	private static String normalizeUsername(String username) {
		return username == null ? null : username.trim();
	}

	@Override
	public List<Deck> getUserDecks(Long userId, int pageSize, int pageNumber) {
		return this.deckService.findByUserId(userId, pageSize, pageNumber);
	}

	@Override
	public DeckListResult getUserDecksPage(Long userId, int pageSize, int pageNumber) {
		return this.deckService.findByUserIdPage(userId, pageSize, pageNumber);
	}
}
