package com.deckbuilder.mtgdeckbuilder.application.tagging;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;

class TaggingModelClientConfigurationTest {
	private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
			.withUserConfiguration(TaggingModelClientConfiguration.class)
			.withBean(ObjectMapper.class, ObjectMapper::new);

	@Test
	void disablesTheClientByDefault() {
		this.contextRunner.run(context -> {
			assertThat(context).hasNotFailed();
			assertThat(context).hasSingleBean(TaggingModelClient.class);
			final TaggingModelClient client = context.getBean(TaggingModelClient.class);
			assertThat(client).isInstanceOf(DisabledTaggingModelClient.class);
			assertThat(client.provider()).isEqualTo("disabled");
			assertThat(client.model()).isEqualTo("disabled");
		});
	}

	@Test
	void createsTheOfflineStubWhenExplicitlyEnabled() {
		this.contextRunner
				.withPropertyValues("tagging.model.enabled=true", "tagging.model.provider=stub")
				.run(context -> {
					assertThat(context).hasNotFailed();
					assertThat(context.getBean(TaggingModelClient.class))
							.isInstanceOf(StubTaggingModelClient.class);
				});
	}

	@Test
	void createsTheHttpClientWithoutContactingTheProviderAtStartup() {
		this.contextRunner
				.withPropertyValues("tagging.model.enabled=true", "tagging.model.provider=openai-compatible",
						"tagging.model.base-url=http://127.0.0.1:1", "tagging.model.model=test-model",
						"tagging.model.api-key=test-key", "tagging.model.timeout=PT1S")
				.run(context -> {
					assertThat(context).hasNotFailed();
					final TaggingModelClient client = context.getBean(TaggingModelClient.class);
					assertThat(client).isInstanceOf(OpenAiCompatibleTaggingModelClient.class);
					assertThat(client.provider()).isEqualTo("openai-compatible");
					assertThat(client.model()).isEqualTo("test-model");
				});
	}

	@Test
	void failsClosedWhenEnabledWithoutRequiredConfiguration() {
		this.contextRunner
				.withPropertyValues("tagging.model.enabled=true", "tagging.model.provider=openai-compatible")
				.run(context -> {
					assertThat(context).hasFailed();
					assertThat(context.getStartupFailure())
							.hasRootCauseInstanceOf(IllegalArgumentException.class)
							.hasRootCauseMessage("Invalid tagging model model");
				});
	}

	@Test
	void failsClosedForUnknownProviderWhenEnabled() {
		this.contextRunner
				.withPropertyValues("tagging.model.enabled=true", "tagging.model.provider=unknown")
				.run(context -> assertThat(context).hasFailed());
	}
}
