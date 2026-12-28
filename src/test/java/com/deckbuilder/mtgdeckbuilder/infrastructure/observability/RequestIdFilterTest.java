package com.deckbuilder.mtgdeckbuilder.infrastructure.observability;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;

class RequestIdFilterTest {
	private final RequestIdFilter filter = new RequestIdFilter();

	@AfterEach
	void clearMdc() {
		MDC.clear();
	}

	@Test
	void reusesSafeIncomingRequestIdAndClearsMdcAfterTheRequest() throws Exception {
		final MockHttpServletRequest request = new MockHttpServletRequest("GET", "/cards");
		request.addHeader(RequestIdFilter.HEADER, "client-request_123");
		final MockHttpServletResponse response = new MockHttpServletResponse();
		final String[] during = new String[1];
		final FilterChain chain = (req, res) -> during[0] = MDC.get(RequestIdFilter.MDC_KEY);

		this.filter.doFilter(request, response, chain);

		assertThat(during[0]).isEqualTo("client-request_123");
		assertThat(response.getHeader(RequestIdFilter.HEADER)).isEqualTo("client-request_123");
		assertThat(MDC.get(RequestIdFilter.MDC_KEY)).isNull();
	}

	@Test
	void replacesMissingOrUnsafeRequestIdAndClearsMdcWhenTheChainFails() {
		for (final String unsafe : new String[]{null, "contains spaces", "x".repeat(65)}) {
			final MockHttpServletRequest request = new MockHttpServletRequest("GET", "/cards");
			if (unsafe != null) {
				request.addHeader(RequestIdFilter.HEADER, unsafe);
			}
			final MockHttpServletResponse response = new MockHttpServletResponse();
			final FilterChain chain = (req, res) -> {
				assertThat(MDC.get(RequestIdFilter.MDC_KEY)).isNotBlank();
				throw new IllegalStateException("boom");
			};

			org.assertj.core.api.Assertions.assertThatThrownBy(() -> this.filter.doFilter(request, response, chain))
					.isInstanceOf(IllegalStateException.class);
			assertThat(response.getHeader(RequestIdFilter.HEADER)).isNotBlank().isNotEqualTo(unsafe);
			assertThat(MDC.get(RequestIdFilter.MDC_KEY)).isNull();
		}
	}
}
