package com.deckbuilder.mtgdeckbuilder.application.tagging;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Duration;

@Component
@ConfigurationProperties(prefix = "tagging.provider")
public class TaggingProviderProperties {
	private Duration timeout = Duration.ofSeconds(30);
	private int maxRetries = 2;
	private Duration initialBackoff = Duration.ofMillis(250);
	private Duration maxBackoff = Duration.ofSeconds(5);
	private int maxConcurrency = 4;
	private long maxRequests = 10_000;
	private long maxTotalTokens = 1_000_000;
	private BigDecimal maxEstimatedCost = new BigDecimal("100");

	public Duration getTimeout() {
		return timeout;
	}

	public void setTimeout(Duration timeout) {
		this.timeout = timeout;
	}

	public int getMaxRetries() {
		return maxRetries;
	}

	public void setMaxRetries(int maxRetries) {
		this.maxRetries = maxRetries;
	}

	public Duration getInitialBackoff() {
		return initialBackoff;
	}

	public void setInitialBackoff(Duration initialBackoff) {
		this.initialBackoff = initialBackoff;
	}

	public Duration getMaxBackoff() {
		return maxBackoff;
	}

	public void setMaxBackoff(Duration maxBackoff) {
		this.maxBackoff = maxBackoff;
	}

	public int getMaxConcurrency() {
		return maxConcurrency;
	}

	public void setMaxConcurrency(int maxConcurrency) {
		this.maxConcurrency = maxConcurrency;
	}

	public long getMaxRequests() {
		return maxRequests;
	}

	public void setMaxRequests(long maxRequests) {
		this.maxRequests = maxRequests;
	}

	public long getMaxTotalTokens() {
		return maxTotalTokens;
	}

	public void setMaxTotalTokens(long maxTotalTokens) {
		this.maxTotalTokens = maxTotalTokens;
	}

	public BigDecimal getMaxEstimatedCost() {
		return maxEstimatedCost;
	}

	public void setMaxEstimatedCost(BigDecimal maxEstimatedCost) {
		this.maxEstimatedCost = maxEstimatedCost;
	}

	public void validate() {
		if (timeout == null || timeout.isZero() || timeout.isNegative()
				|| maxRetries < 0
				|| initialBackoff == null || initialBackoff.isNegative()
				|| maxBackoff == null || maxBackoff.isNegative()
				|| initialBackoff.compareTo(maxBackoff) > 0
				|| maxConcurrency < 1 || maxRequests < 1 || maxTotalTokens < 1
				|| maxEstimatedCost == null || maxEstimatedCost.signum() <= 0) {
			throw new IllegalArgumentException("Invalid tagging provider options");
		}
	}
}
