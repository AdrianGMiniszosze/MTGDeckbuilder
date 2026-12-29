package com.deckbuilder.mtgdeckbuilder.application.tagging;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TaggingModelClientPropertiesTest {
	@Test
	void exposesSafeDefaultsAndDoesNotValidateWhileDisabled() {
		final TaggingModelClientProperties properties = new TaggingModelClientProperties();

		assertThat(properties.isEnabled()).isFalse();
		assertThat(properties.getProvider()).isEqualTo("openai-compatible");
		assertThat(properties.getPath()).isEqualTo("/v1/chat/completions");
		assertThat(properties.getTimeout()).isEqualTo(Duration.ofSeconds(30));
		properties.setModel(null);
		properties.setBaseUrl(null);
		properties.setApiKey(null);
		properties.setTimeout(null);
		assertThatCode(properties::validate).doesNotThrowAnyException();
	}

	@Test
	void acceptsCompleteOpenAiCompatibleConfigurationOverHttpAndHttps() {
		final TaggingModelClientProperties http = completeProperties("http://localhost:8080");
		assertThatCode(http::validate).doesNotThrowAnyException();

		final TaggingModelClientProperties https = completeProperties("https://provider.example.test/base/");
		assertThatCode(https::validate).doesNotThrowAnyException();
	}

	@Test
	void acceptsStubConfigurationWithoutNetworkSettings() {
		final TaggingModelClientProperties properties = new TaggingModelClientProperties();
		properties.setEnabled(true);
		properties.setProvider("stub");
		properties.setModel(null);
		properties.setBaseUrl(null);
		properties.setPath(null);
		properties.setApiKey(null);

		assertThatCode(properties::validate).doesNotThrowAnyException();
	}

	@Test
	void rejectsUnknownNullAndStubInvalidTimeoutConfiguration() {
		final TaggingModelClientProperties unknown = completeProperties("http://localhost:8080");
		unknown.setProvider("unknown");
		assertThatThrownBy(unknown::validate).isInstanceOf(IllegalArgumentException.class);

		final TaggingModelClientProperties nullProvider = completeProperties("http://localhost:8080");
		nullProvider.setProvider(null);
		assertThatThrownBy(nullProvider::validate).isInstanceOf(IllegalArgumentException.class);

		final TaggingModelClientProperties stub = new TaggingModelClientProperties();
		stub.setEnabled(true);
		stub.setProvider("stub");
		stub.setTimeout(Duration.ZERO);
		assertThatThrownBy(stub::validate).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void rejectsNullZeroAndNegativeTimeouts() {
		for (final Duration timeout : new Duration[] { null, Duration.ZERO, Duration.ofMillis(-1) }) {
			final TaggingModelClientProperties properties = completeProperties("http://localhost:8080");
			properties.setTimeout(timeout);
			assertThatThrownBy(properties::validate).isInstanceOf(IllegalArgumentException.class);
		}
	}

	@Test
	void rejectsIncompleteOrUnsafeOpenAiCompatibleSettings() {
		assertInvalid(properties -> properties.setModel(null));
		assertInvalid(properties -> properties.setModel(" "));
		assertInvalid(properties -> properties.setBaseUrl(null));
		assertInvalid(properties -> properties.setBaseUrl(" "));
		assertInvalid(properties -> properties.setBaseUrl("http://bad host"));
		assertInvalid(properties -> properties.setBaseUrl("ftp://localhost"));
		assertInvalid(properties -> properties.setBaseUrl("http:///path"));
		assertInvalid(properties -> properties.setBaseUrl("http://user:pass@localhost"));
		assertInvalid(properties -> properties.setBaseUrl("http://localhost/?query=1"));
		assertInvalid(properties -> properties.setBaseUrl("http://localhost/#fragment"));
		assertInvalid(properties -> properties.setPath(null));
		assertInvalid(properties -> properties.setPath(" "));
		assertInvalid(properties -> properties.setPath("v1/chat/completions"));
		assertInvalid(properties -> properties.setPath("/v1 /chat"));
		assertInvalid(properties -> properties.setPath("/v1\u0001/chat"));
		assertInvalid(properties -> properties.setPath("/v1/chat?query=1"));
		assertInvalid(properties -> properties.setPath("/v1/chat#fragment"));
		assertInvalid(properties -> properties.setApiKey(null));
		assertInvalid(properties -> properties.setApiKey(" "));
		assertInvalid(properties -> properties.setApiKey("secret\nleak"));
		assertInvalid(properties -> properties.setApiKey("secret value"));
		assertInvalid(properties -> properties.setApiKey("secret\u007fvalue"));
	}

	private static void assertInvalid(java.util.function.Consumer<TaggingModelClientProperties> mutation) {
		final TaggingModelClientProperties properties = completeProperties("http://localhost:8080");
		mutation.accept(properties);
		assertThatThrownBy(properties::validate).isInstanceOf(IllegalArgumentException.class);
	}

	private static TaggingModelClientProperties completeProperties(String baseUrl) {
		final TaggingModelClientProperties properties = new TaggingModelClientProperties();
		properties.setEnabled(true);
		properties.setProvider("openai-compatible");
		properties.setBaseUrl(baseUrl);
		properties.setPath("/v1/chat/completions");
		properties.setModel("test-model");
		properties.setApiKey("test-key");
		properties.setTimeout(Duration.ofSeconds(5));
		return properties;
	}
}
