package com.deckbuilder.mtgdeckbuilder.contract.config;

import com.deckbuilder.apigenerator.openapi.api.model.CollectionEntryDTO;
import com.deckbuilder.apigenerator.openapi.api.model.UserDTO;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Jackson Config Tests")
class JacksonConfigTest {

	private ObjectMapper objectMapper;

	@BeforeEach
	void setUp() {
		this.objectMapper = new ObjectMapper();
		this.objectMapper.registerModule(new JacksonConfig().userPasswordMixin());
		this.objectMapper.registerModule(new JacksonConfig().collectionEntryTimeMixin());
	}

	@Test
	@DisplayName("Should never serialize the password field")
	void shouldNotSerializePassword() throws Exception {
		// Given
		final UserDTO user = UserDTO.builder().id(1).name("John Doe").username("johndoe")
				.email("john@example.com").country("USA").hashed_password("super-secret-hash").build();

		// When
		final String json = this.objectMapper.writeValueAsString(user);

		// Then
		assertThat(json).doesNotContain("hashed_password").doesNotContain("super-secret-hash");
		assertThat(json).contains("\"username\":\"johndoe\"");
	}

	@Test
	@DisplayName("Should still accept the password when deserializing")
	void shouldDeserializePassword() throws Exception {
		// Given
		final String json = """
				{"id":1,"name":"John Doe","username":"johndoe","email":"john@example.com","country":"USA",
				 "hashed_password":"super-secret-hash"}
				""";

		// When
		final UserDTO user = this.objectMapper.readValue(json, UserDTO.class);

		// Then
		assertThat(user.getHashed_password()).isEqualTo("super-secret-hash");
	}

	@Test
	@DisplayName("Should serialize collection updated_at as an explicit UTC instant")
	void shouldSerializeCollectionUpdatedAtWithUtcOffset() throws Exception {
		final CollectionEntryDTO dto = CollectionEntryDTO.builder()
			.id(1)
			.card_id(5)
			.card_name("Lightning Bolt")
			.finish(CollectionEntryDTO.Finish.NONFOIL)
			.condition(CollectionEntryDTO.Condition.NEAR_MINT)
			.language("en")
			.quantity(1)
			.updated_at(LocalDateTime.of(2026, 1, 2, 3, 4))
			.build();

		final String json = this.objectMapper.writeValueAsString(dto);
		final String updatedAt = this.objectMapper.readTree(json).get("updated_at").asText();

		assertThat(updatedAt).isEqualTo("2026-01-02T03:04:00Z");
		assertThat(OffsetDateTime.parse(updatedAt).toInstant())
			.isEqualTo(LocalDateTime.of(2026, 1, 2, 3, 4).toInstant(ZoneOffset.UTC));
	}
}
