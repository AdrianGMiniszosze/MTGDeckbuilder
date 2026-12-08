package com.deckbuilder.mtgdeckbuilder.infrastructure;

import com.deckbuilder.mtgdeckbuilder.infrastructure.model.UserEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<UserEntity, Long> {
	Optional<UserEntity> findByUsernameIgnoreCase(String username);
	Optional<UserEntity> findByEmailIgnoreCase(String email);
	boolean existsByUsernameIgnoreCase(String username);
	boolean existsByEmailIgnoreCase(String email);
	boolean existsByUsernameIgnoreCaseAndIdNot(String username, Long id);
	boolean existsByEmailIgnoreCaseAndIdNot(String email, Long id);
	boolean existsByRole(String role);
}
