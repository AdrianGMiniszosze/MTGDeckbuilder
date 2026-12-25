package com.deckbuilder.mtgdeckbuilder.integration;

import com.deckbuilder.mtgdeckbuilder.application.UserService;
import com.deckbuilder.mtgdeckbuilder.infrastructure.UserRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.LastAdminCannotBeDeletedException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.UserNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.UserEntity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

class UserDeletionConcurrencyIntegrationTest extends PostgresIntegrationTest {

	private final List<Long> adminIds = new ArrayList<>();

	@Autowired
	private UserService userService;

	@Autowired
	private UserRepository userRepository;

	@BeforeEach
	void setUp() {
		final String suffix = UUID.randomUUID().toString().substring(0, 8);
		this.adminIds.add(saveAdmin("deleteadmina" + suffix));
		this.adminIds.add(saveAdmin("deleteadminb" + suffix));
	}

	@AfterEach
	void cleanUp() {
		this.userRepository.deleteAllById(this.adminIds);
		this.adminIds.clear();
	}

	@Test
	void concurrentDeletesCannotRemoveBothAdministrators() throws Exception {
		final CountDownLatch ready = new CountDownLatch(2);
		final CountDownLatch start = new CountDownLatch(1);
		final ExecutorService executor = Executors.newFixedThreadPool(2);
		try {
			final List<Future<Boolean>> attempts = this.adminIds.stream()
					.map(id -> executor.submit(() -> {
						ready.countDown();
						if (!start.await(5, TimeUnit.SECONDS)) {
							throw new IllegalStateException("Timed out waiting to start concurrent deletes");
						}
						try {
							this.userService.deleteById(id);
							return true;
						} catch (LastAdminCannotBeDeletedException | UserNotFoundException exception) {
							return false;
						}
					}))
					.toList();

			assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
			start.countDown();
			assertThat(attempts.stream().map(future -> get(future)).toList())
					.containsExactlyInAnyOrder(true, false);
			assertThat(this.userRepository.findAllById(this.adminIds)).hasSize(1);
		} finally {
			start.countDown();
			executor.shutdownNow();
		}
	}

	private Long saveAdmin(String username) {
		final UserEntity admin = new UserEntity();
		admin.setName(username);
		admin.setUsername(username);
		admin.setEmail(username + "@example.test");
		admin.setCountry("USA");
		admin.setHashedPassword("hashed-password");
		admin.setRole("ADMIN");
		admin.setIsActive(true);
		admin.setEmailVerifiedAt(LocalDateTime.now());
		admin.setCreatedAt(LocalDateTime.now());
		return this.userRepository.saveAndFlush(admin).getId();
	}

	private static boolean get(Future<Boolean> future) {
		try {
			return future.get(10, TimeUnit.SECONDS);
		} catch (Exception exception) {
			throw new AssertionError("Concurrent user deletion failed", exception);
		}
	}
}
