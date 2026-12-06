package com.deckbuilder.mtgdeckbuilder.application;

import com.deckbuilder.mtgdeckbuilder.model.Deck;
import com.deckbuilder.mtgdeckbuilder.model.DeckListResult;
import com.deckbuilder.mtgdeckbuilder.model.User;

import java.util.List;
import java.util.Optional;

public interface UserService {
	List<User> findAll(int pageSize, int pageNumber);
	Optional<User> findById(Long id);
	Optional<User> findByUsername(String username);
	Optional<User> findByUsernameOrEmail(String identifier);
	Optional<User> findByEmail(String email);
	User create(User user);
	User createUnverified(User user);
	User update(Long id, User user);
	User recordLogin(Long id);
	User verifyEmail(Long id);
	User resetPassword(Long id, String rawPassword);
	User changePassword(Long id, String rawPassword);
	User stageEmailChange(Long id, String newEmail);
	User confirmEmailChange(Long id, String newEmail);
	boolean existsByEmail(String email);
	void deleteById(Long id);
	List<Deck> getUserDecks(Long userId, int pageSize, int pageNumber);
	DeckListResult getUserDecksPage(Long userId, int pageSize, int pageNumber);
}
