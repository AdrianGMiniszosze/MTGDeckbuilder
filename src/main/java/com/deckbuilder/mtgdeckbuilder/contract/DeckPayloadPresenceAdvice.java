package com.deckbuilder.mtgdeckbuilder.contract;

import com.deckbuilder.apigenerator.openapi.api.model.DeckDTO;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.RequestBodyTooLargeException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.ObjectMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.servlet.mvc.method.annotation.RequestBodyAdviceAdapter;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Type;
import java.util.HashSet;
import java.util.Set;

/**
 * Records the JSON fields of a deck request before Jackson binds them to the
 * generated DTO, whose {@code @Singular} arrays cannot tell "absent" from
 * "empty".
 */
@ControllerAdvice
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class DeckPayloadPresenceAdvice extends RequestBodyAdviceAdapter {

	private final ObjectMapper objectMapper;
	private final int maxJsonBodyBytes;

	@Autowired
	public DeckPayloadPresenceAdvice(ObjectMapper objectMapper,
			@Value("${app.http.max-json-body-bytes:1000000}") int maxJsonBodyBytes) {
		if (maxJsonBodyBytes < 1 || maxJsonBodyBytes == Integer.MAX_VALUE) {
			throw new IllegalArgumentException("app.http.max-json-body-bytes must be between 1 and 2147483646");
		}
		this.objectMapper = objectMapper;
		this.maxJsonBodyBytes = maxJsonBodyBytes;
	}

	DeckPayloadPresenceAdvice(ObjectMapper objectMapper) {
		this(objectMapper, 1_000_000);
	}

	@Override
	public boolean supports(MethodParameter methodParameter, Type targetType,
			Class<? extends HttpMessageConverter<?>> converterType) {
		return JacksonJsonHttpMessageConverter.class.isAssignableFrom(converterType);
	}

	@Override
	public HttpInputMessage beforeBodyRead(HttpInputMessage inputMessage, MethodParameter parameter, Type targetType,
			Class<? extends HttpMessageConverter<?>> converterType) throws IOException {
		final long contentLength = inputMessage.getHeaders().getContentLength();
		if (contentLength > this.maxJsonBodyBytes) {
			throw new RequestBodyTooLargeException(this.maxJsonBodyBytes);
		}
		final byte[] body = inputMessage.getBody().readNBytes(this.maxJsonBodyBytes + 1);
		if (body.length > this.maxJsonBodyBytes) {
			throw new RequestBodyTooLargeException(this.maxJsonBodyBytes);
		}
		final RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
		if (attributes != null) {
			attributes.setAttribute(DeckPayloadFields.ATTRIBUTE, this.fieldNames(body),
					RequestAttributes.SCOPE_REQUEST);
		}
		return new CachedBodyHttpInputMessage(inputMessage.getHeaders(), body);
	}

	private Set<String> fieldNames(byte[] body) {
		if (body.length == 0) {
			return Set.of();
		}
		try (JsonParser parser = this.objectMapper.createParser(body)) {
			if (parser.nextToken() != JsonToken.START_OBJECT) {
				return Set.of();
			}
			final Set<String> names = new HashSet<>();
			JsonToken token;
			while ((token = parser.nextToken()) != JsonToken.END_OBJECT) {
				if (token != JsonToken.PROPERTY_NAME) {
					return Set.of();
				}
				names.add(parser.currentName());
				parser.nextToken();
				parser.skipChildren();
			}
			return Set.copyOf(names);
		}
		catch (JacksonException exception) {
			// Binding will report the malformed body with its own 400.
			return Set.of();
		}
	}

	private static final class CachedBodyHttpInputMessage implements HttpInputMessage {

		private final HttpHeaders headers;
		private final byte[] body;

		private CachedBodyHttpInputMessage(HttpHeaders headers, byte[] body) {
			this.headers = headers;
			this.body = body;
		}

		@Override
		public InputStream getBody() {
			return new ByteArrayInputStream(this.body);
		}

		@Override
		public HttpHeaders getHeaders() {
			return this.headers;
		}
	}
}
