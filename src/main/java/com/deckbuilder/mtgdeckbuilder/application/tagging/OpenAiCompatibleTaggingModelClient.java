package com.deckbuilder.mtgdeckbuilder.application.tagging;

import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingModelRequest;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingModelResponse;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Neutral OpenAI-compatible chat-completions client. It performs no network
 * call until {@link #generate(TaggingModelRequest)} is invoked and never logs
 * requests, responses or credentials.
 */
public class OpenAiCompatibleTaggingModelClient implements TaggingModelClient {
	private final TaggingModelClientProperties properties;
	private final ObjectMapper objectMapper;
	private final TaggingPromptBuilder promptBuilder;
	private final HttpClient httpClient;
	private final URI endpoint;

	public OpenAiCompatibleTaggingModelClient(TaggingModelClientProperties properties, ObjectMapper objectMapper) {
		this.properties = Objects.requireNonNull(properties, "properties");
		this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper");
		if (!properties.isEnabled() || !TaggingModelClientProperties.OPENAI_COMPATIBLE.equals(properties.getProvider())) {
			throw new IllegalArgumentException("Tagging model client is not enabled for openai-compatible provider");
		}
		properties.validate();
		this.promptBuilder = new TaggingPromptBuilder(objectMapper);
		this.endpoint = URI.create(properties.getBaseUrl().replaceAll("/+$", "") + properties.getPath());
		this.httpClient = HttpClient.newBuilder()
				.connectTimeout(properties.getTimeout())
				.followRedirects(HttpClient.Redirect.NEVER)
				.build();
	}

	@Override
	public String provider() {
		return TaggingModelClientProperties.OPENAI_COMPATIBLE;
	}

	@Override
	public String model() {
		return this.properties.getModel();
	}

	@Override
	public TaggingModelResponse generate(TaggingModelRequest request) {
		Objects.requireNonNull(request, "request");
		final String body = buildRequestBody(request);
		final HttpRequest httpRequest = HttpRequest.newBuilder(this.endpoint)
				.timeout(this.properties.getTimeout())
				.header("Authorization", "Bearer " + this.properties.getApiKey())
				.header("Content-Type", "application/json")
				.header("Accept", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
				.build();
		final HttpResponse<String> response;
		try {
			response = this.httpClient.send(httpRequest,
					HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
		} catch (HttpTimeoutException exception) {
			throw new TaggingProviderTimeoutException("PROVIDER_TIMEOUT");
		} catch (IOException exception) {
			throw new TaggingProviderException("PROVIDER_UNAVAILABLE", true);
		} catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
			throw new TaggingProviderException("PROVIDER_INTERRUPTED", false);
		}
		final int status = response.statusCode();
		if (status < 200 || status >= 300) {
			if (status == 408 || status == 425 || status == 429 || status >= 500) {
				throw new TaggingProviderException("PROVIDER_HTTP_ERROR", true);
			}
			throw new TaggingProviderException("PROVIDER_REQUEST_REJECTED", false);
		}
		return parseResponse(response.body());
	}

	private String buildRequestBody(TaggingModelRequest request) {
		final TaggingPromptBuilder.Prompt prompt = this.promptBuilder.build(request);
		final List<Map<String, Object>> messages = new ArrayList<>();
		messages.add(message("system", prompt.system()));
		messages.add(message("user", prompt.user()));

		final Map<String, Object> responseFormat = new LinkedHashMap<>();
		responseFormat.put("type", "json_object");

		final Map<String, Object> body = new LinkedHashMap<>();
		body.put("model", this.properties.getModel());
		body.put("temperature", 0);
		body.put("stream", false);
		body.put("response_format", responseFormat);
		body.put("messages", messages);
		return this.objectMapper.writeValueAsString(body);
	}

	private static Map<String, Object> message(String role, String content) {
		final Map<String, Object> message = new LinkedHashMap<>();
		message.put("role", role);
		message.put("content", content);
		return message;
	}

	private TaggingModelResponse parseResponse(String body) {
		final JsonNode root;
		try {
			root = this.objectMapper.readTree(body);
		} catch (JacksonException exception) {
			throw invalidResponse();
		}
		if (root == null || !root.isObject()) {
			throw invalidResponse();
		}
		final JsonNode choices = root.get("choices");
		if (choices == null || !choices.isArray() || choices.size() == 0) {
			throw invalidResponse();
		}
		final JsonNode message = choices.get(0).get("message");
		if (message == null || !message.isObject()) {
			throw invalidResponse();
		}
		final JsonNode content = message.get("content");
		if (content == null || !content.isString()) {
			throw invalidResponse();
		}
		Long inputTokens = null;
		Long outputTokens = null;
		BigDecimal estimatedCost = null;
		final JsonNode usage = root.get("usage");
		if (usage != null && !usage.isNull()) {
			if (!usage.isObject()) {
				throw invalidResponse();
			}
			inputTokens = optionalNonNegativeLong(usage, "prompt_tokens");
			outputTokens = optionalNonNegativeLong(usage, "completion_tokens");
			estimatedCost = optionalCost(usage);
		}
		return new TaggingModelResponse(content.stringValue(), inputTokens, outputTokens, estimatedCost);
	}

	private static Long optionalNonNegativeLong(JsonNode usage, String field) {
		final JsonNode node = usage.get(field);
		if (node == null || node.isNull()) {
			return null;
		}
		if (!node.isIntegralNumber() || !node.canConvertToLong()) {
			throw invalidResponse();
		}
		final long value = node.longValue();
		if (value < 0) {
			throw invalidResponse();
		}
		return value;
	}

	private static BigDecimal optionalCost(JsonNode usage) {
		JsonNode node = usage.get("estimated_cost");
		if (node == null || node.isNull()) {
			node = usage.get("cost");
		}
		if (node == null || node.isNull()) {
			return null;
		}
		final BigDecimal cost;
		if (node.isNumber()) {
			cost = node.decimalValue();
		} else if (node.isString()) {
			try {
				cost = new BigDecimal(node.stringValue());
			} catch (NumberFormatException exception) {
				throw invalidResponse();
			}
		} else {
			throw invalidResponse();
		}
		if (cost.signum() < 0) {
			throw invalidResponse();
		}
		return cost;
	}

	private static TaggingProviderException invalidResponse() {
		return new TaggingProviderException("PROVIDER_RESPONSE_INVALID", false);
	}
}
