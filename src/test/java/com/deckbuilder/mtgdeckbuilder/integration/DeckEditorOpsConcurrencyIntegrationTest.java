package com.deckbuilder.mtgdeckbuilder.integration;

import com.deckbuilder.mtgdeckbuilder.application.DeckService;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CardInDeckRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CardRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.DeckRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.FormatRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.UserRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.StaleDeckVersionException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardInDeckEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.FormatEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.UserEntity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Deck editor optimistic concurrency integration tests")
class DeckEditorOpsConcurrencyIntegrationTest extends PostgresIntegrationTest {

	@Autowired
	private DeckService deckService;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private DeckRepository deckRepository;

	@Autowired
	private CardRepository cardRepository;

	@Autowired
	private CardInDeckRepository cardInDeckRepository;

	@Autowired
	private FormatRepository formatRepository;

	private UserEntity user;
	private FormatEntity format;
	private CardEntity card;
	private DeckEntity deck;

	@BeforeEach
	void setUp() {
		final String suffix = UUID.randomUUID().toString().substring(0, 8);
		this.user = new UserEntity();
		this.user.setName("Concurrent Editor " + suffix);
		this.user.setUsername("editorconc" + suffix);
		this.user.setEmail("editorconc" + suffix + "@example.com");
		this.user.setCountry("USA");
		this.user.setHashedPassword("hashed-password");
		this.user.setRole("USER");
		this.user.setIsActive(true);
		this.user.setEmailVerifiedAt(LocalDateTime.now());
		this.user.setCreatedAt(LocalDateTime.now());
		this.user = this.userRepository.save(this.user);
		authenticateAs(this.user.getId(), this.user.getUsername());

		this.format = this.formatRepository.save(FormatEntity.builder()
			.name("Editor Conc " + suffix)
			.minDeckSize(0)
			.maxCopies(4)
			.tracksLegality(false)
			.build());

		this.card = new CardEntity();
		this.card.setName("Conc Card " + suffix);
		this.card.setOracleId(UUID.randomUUID());
		this.card.setScryfallId(UUID.randomUUID());
		this.card.setRarity("rare");
		this.card.setCmc(1);
		this.card.setCardType("Instant");
		this.card.setTypeLine("Instant");
		this.card.setCardText("");
		this.card.setImageUrl("https://example.test/conc-card.jpg");
		this.card.setLanguage("en");
		this.card.setFoil(false);
		this.card.setPromo(false);
		this.card.setGameChanger(false);
		this.card.setIsBasicLand(false);
		this.card.setCollectorNumber("1");
		this.card = this.cardRepository.save(this.card);

		this.deck = new DeckEntity();
		this.deck.setName("Concurrent Editor Deck " + suffix);
		this.deck.setUserId(this.user.getId());
		this.deck.setFormatId(this.format.getId());
		this.deck.setStatus("draft");
		this.deck.setIsPrivate(true);
		this.deck = this.deckRepository.saveAndFlush(this.deck);

		this.cardInDeckRepository.saveAndFlush(CardInDeckEntity.builder()
			.deckId(this.deck.getId())
			.cardId(this.card.getId())
			.quantity(1)
			.section("main")
			.finish("nonfoil")
			.addedAt(LocalDateTime.now())
			.build());
	}

	@AfterEach
	void cleanUp() {
		SecurityContextHolder.clearContext();
		if (this.deck != null) {
			this.deckRepository.deleteById(this.deck.getId());
		}
		if (this.card != null) {
			this.cardRepository.deleteById(this.card.getId());
		}
		if (this.format != null) {
			this.formatRepository.deleteById(this.format.getId());
		}
		if (this.user != null) {
			this.userRepository.deleteById(this.user.getId());
		}
	}

	@Test
	@DisplayName("Should serialize concurrent writes with the same If-Match and reject the straggler")
	void shouldSerializeConcurrentWritesWithIfMatch() throws Exception {
		final CountDownLatch ready = new CountDownLatch(2);
		final CountDownLatch start = new CountDownLatch(1);
		final ExecutorService executor = Executors.newFixedThreadPool(2);
		final var securityContext = SecurityContextHolder.getContext();
		try {
			final Callable<Object> write = () -> {
				SecurityContextHolder.setContext(securityContext);
				try {
					ready.countDown();
					start.await();
					try {
						return this.deckService.setCardQuantityWithValidation(this.deck.getId(), this.card.getId(), 2,
								"main", "nonfoil", 1L);
					} catch (StaleDeckVersionException exception) {
						return exception;
					}
				} finally {
					SecurityContextHolder.clearContext();
				}
			};
			final Future<Object> first = executor.submit(write);
			final Future<Object> second = executor.submit(write);
			assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
			start.countDown();

			final List<Object> outcomes = List.of(first.get(10, TimeUnit.SECONDS),
					second.get(10, TimeUnit.SECONDS));
			assertThat(outcomes.stream().filter(DeckService.DeckWithValidation.class::isInstance)).hasSize(1);
			assertThat(outcomes.stream().filter(StaleDeckVersionException.class::isInstance)).hasSize(1);
		} finally {
			executor.shutdownNow();
		}

		final DeckEntity stored = this.deckRepository.findById(this.deck.getId()).orElseThrow();
		assertThat(stored.getVersion()).isEqualTo(2L);
		assertThat(this.cardInDeckRepository.findByDeckId(this.deck.getId()))
			.singleElement()
			.satisfies(row -> assertThat(row.getQuantity()).isEqualTo(2));
	}

	private static void authenticateAs(Long userId, String username) {
		final Jwt jwt = Jwt.withTokenValue("integration-test")
			.header("alg", "none")
			.subject(username)
			.claim("uid", userId)
			.claim("role", "USER")
			.build();
		final var context = SecurityContextHolder.createEmptyContext();
		context.setAuthentication(new JwtAuthenticationToken(jwt,
			List.of(new SimpleGrantedAuthority("ROLE_USER"))));
		SecurityContextHolder.setContext(context);
	}
}
