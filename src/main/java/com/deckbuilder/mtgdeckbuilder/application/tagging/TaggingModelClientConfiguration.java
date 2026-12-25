package com.deckbuilder.mtgdeckbuilder.application.tagging;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class TaggingModelClientConfiguration {
	@Bean
	@ConditionalOnMissingBean(TaggingModelClient.class)
	TaggingModelClient disabledTaggingModelClient() {
		return new DisabledTaggingModelClient();
	}
}
