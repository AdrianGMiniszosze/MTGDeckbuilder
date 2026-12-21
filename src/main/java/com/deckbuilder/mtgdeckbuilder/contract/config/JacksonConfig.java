package com.deckbuilder.mtgdeckbuilder.contract.config;

import com.deckbuilder.apigenerator.openapi.api.model.CollectionEntryDTO;
import com.deckbuilder.apigenerator.openapi.api.model.UserDTO;
import com.fasterxml.jackson.annotation.JsonProperty;
import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.JacksonModule;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.ser.std.StdSerializer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

/**
 * The OpenAPI generator ignores {@code writeOnly: true}, so the password field
 * is hidden from responses with a Jackson mixin instead of editing generated
 * code. Deserialization still accepts it. Collection timestamps use a second
 * mixin to emit the UTC instant with an explicit {@code Z} offset because the
 * generated DTO uses {@code LocalDateTime}.
 */
@Configuration
public class JacksonConfig {

	@Bean
	public JacksonModule userPasswordMixin() {
		return new SimpleModule().setMixInAnnotation(UserDTO.class, UserPasswordMixin.class);
	}

	@Bean
	public JacksonModule collectionEntryTimeMixin() {
		return new SimpleModule().setMixInAnnotation(CollectionEntryDTO.class, CollectionEntryTimeMixin.class);
	}

	abstract static class UserPasswordMixin {
		@JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
		abstract String getHashed_password();
	}

	abstract static class CollectionEntryTimeMixin {
		@JsonSerialize(using = UtcLocalDateTimeSerializer.class)
		abstract LocalDateTime getUpdated_at();
	}

	static final class UtcLocalDateTimeSerializer extends StdSerializer<LocalDateTime> {

		UtcLocalDateTimeSerializer() {
			super(LocalDateTime.class);
		}

		@Override
		public void serialize(LocalDateTime value, JsonGenerator generator, SerializationContext provider) {
			generator.writeString(value.toInstant(ZoneOffset.UTC).toString());
		}
	}
}
