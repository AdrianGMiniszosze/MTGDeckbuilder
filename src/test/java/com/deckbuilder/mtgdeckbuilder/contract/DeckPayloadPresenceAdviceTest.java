package com.deckbuilder.mtgdeckbuilder.contract;

import com.deckbuilder.apigenerator.openapi.api.model.DeckDTO;
import com.deckbuilder.apigenerator.openapi.api.model.LoginRequestDTO;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.StringHttpMessageConverter;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Deck payload presence")
class DeckPayloadPresenceAdviceTest {

	private final DeckPayloadPresenceAdvice advice = new DeckPayloadPresenceAdvice(new ObjectMapper());

	@BeforeEach
	@AfterEach
	void clearRequest() {
		RequestContextHolder.resetRequestAttributes();
	}

	@Test
	@DisplayName("Should limit and replay every JSON request body")
	void shouldCoverEveryJsonBody() throws Exception {
		final Class<? extends HttpMessageConverter<?>> json = JacksonJsonHttpMessageConverter.class;

		assertThat(this.advice.supports(parameter(DeckDTO.class), DeckDTO.class, json)).isTrue();
		assertThat(this.advice.supports(parameter(LoginRequestDTO.class), LoginRequestDTO.class, json)).isTrue();
		assertThat(this.advice.supports(parameter(String.class), String.class,
				StringHttpMessageConverter.class)).isFalse();
	}

	@Test
	@DisplayName("Should record the JSON fields and replay the body")
	void shouldRecordFieldsAndReplayBody() throws Exception {
		final MockHttpServletRequest request = this.request();
		final byte[] body = "{\"deck_name\":\"D\",\"commander_card_ids\":[],\"metadata\":{\"nested\":true}}"
				.getBytes(StandardCharsets.UTF_8);

		final HttpInputMessage cached = this.advice.beforeBodyRead(new MockHttpInputMessage(body),
				parameter(DeckDTO.class), DeckDTO.class, JacksonJsonHttpMessageConverter.class);

		assertThat(request.getAttribute(DeckPayloadFields.ATTRIBUTE))
			.isEqualTo(Set.of("deck_name", "commander_card_ids", "metadata"));
		assertThat(cached.getBody().readAllBytes()).isEqualTo(body);
	}

	@Test
	@DisplayName("Should reject a JSON body larger than the configured maximum")
	void shouldRejectOversizedBodyBeforeBufferingIt() {
		final byte[] oversizedBody = new byte[1_000_001];

		assertThatThrownBy(() -> this.advice.beforeBodyRead(new MockHttpInputMessage(oversizedBody),
				parameter(DeckDTO.class), DeckDTO.class, JacksonJsonHttpMessageConverter.class))
			.isInstanceOf(RuntimeException.class)
			.hasMessage("JSON request body exceeds 1000000 bytes");
		assertThatThrownBy(() -> this.advice.beforeBodyRead(new MockHttpInputMessage(oversizedBody),
				parameter(LoginRequestDTO.class), LoginRequestDTO.class, JacksonJsonHttpMessageConverter.class))
			.isInstanceOf(RuntimeException.class)
			.hasMessage("JSON request body exceeds 1000000 bytes");
	}

	@Test
	@DisplayName("Should tolerate empty, non-object and malformed bodies")
	void shouldTolerateOddBodies() throws Exception {
		final MockHttpServletRequest request = this.request();

		this.advice.beforeBodyRead(new MockHttpInputMessage(new byte[0]), parameter(DeckDTO.class), DeckDTO.class,
				JacksonJsonHttpMessageConverter.class);
		assertThat(request.getAttribute(DeckPayloadFields.ATTRIBUTE)).isEqualTo(Set.of());

		this.advice.beforeBodyRead(new MockHttpInputMessage("[]".getBytes(StandardCharsets.UTF_8)),
				parameter(DeckDTO.class), DeckDTO.class, JacksonJsonHttpMessageConverter.class);
		assertThat(request.getAttribute(DeckPayloadFields.ATTRIBUTE)).isEqualTo(Set.of());

		this.advice.beforeBodyRead(new MockHttpInputMessage("{".getBytes(StandardCharsets.UTF_8)),
				parameter(DeckDTO.class), DeckDTO.class, JacksonJsonHttpMessageConverter.class);
		assertThat(request.getAttribute(DeckPayloadFields.ATTRIBUTE)).isEqualTo(Set.of());
	}

	@Test
	@DisplayName("Should replay the body outside a web request")
	void shouldReplayBodyOutsideRequest() throws Exception {
		final byte[] body = "{\"deck_name\":\"D\"}".getBytes(StandardCharsets.UTF_8);

		final HttpInputMessage cached = this.advice.beforeBodyRead(new MockHttpInputMessage(body),
				parameter(DeckDTO.class), DeckDTO.class, JacksonJsonHttpMessageConverter.class);

		assertThat(cached.getBody().readAllBytes()).isEqualTo(body);
		assertThat(DeckPayloadFields.wasSent(DeckPayloadFields.DECK_CONTENTS)).isTrue();
	}

	@Test
	@DisplayName("Should distinguish absent fields from empty arrays")
	void shouldDistinguishAbsentFields() {
		this.request().setAttribute(DeckPayloadFields.ATTRIBUTE, Set.of("deck_name"));

		assertThat(DeckPayloadFields.wasSent("deck_name")).isTrue();
		assertThat(DeckPayloadFields.wasSent(DeckPayloadFields.DECK_CONTENTS)).isFalse();
		assertThat(DeckPayloadFields.wasSent(DeckPayloadFields.COMMANDER_CARD_IDS)).isFalse();
	}

	@Test
	@DisplayName("Should assume a complete payload when nothing was recorded")
	void shouldAssumeCompletePayloadWithoutRecord() {
		this.request();

		assertThat(DeckPayloadFields.wasSent(DeckPayloadFields.DECK_CONTENTS)).isTrue();
	}

	private MockHttpServletRequest request() {
		final MockHttpServletRequest request = new MockHttpServletRequest();
		RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
		return request;
	}

	private static MethodParameter parameter(Class<?> type) throws NoSuchMethodException {
		return new MethodParameter(DeckPayloadPresenceAdviceTest.class.getDeclaredMethod("sample", type), 0);
	}

	@SuppressWarnings("unused")
	private void sample(DeckDTO deckDTO) {
	}

	@SuppressWarnings("unused")
	private void sample(LoginRequestDTO loginRequestDTO) {
	}

	@SuppressWarnings("unused")
	private void sample(String value) {
	}
}
