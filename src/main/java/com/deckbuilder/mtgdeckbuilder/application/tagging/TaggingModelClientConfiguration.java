package com.deckbuilder.mtgdeckbuilder.application.tagging;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.ObjectMapper;

@Configuration
@EnableConfigurationProperties(TaggingModelClientProperties.class)
public class TaggingModelClientConfiguration {
	@Bean
	@ConditionalOnMissingBean(TaggingModelClient.class)
	TaggingModelClient taggingModelClient(TaggingModelClientProperties properties, ObjectMapper objectMapper) {
		if (!properties.isEnabled()) {
			return new DisabledTaggingModelClient();
		}
		properties.validate();
		if (TaggingModelClientProperties.STUB.equals(properties.getProvider())) {
			return new StubTaggingModelClient();
		}
		return new OpenAiCompatibleTaggingModelClient(properties, objectMapper);
	}
}
