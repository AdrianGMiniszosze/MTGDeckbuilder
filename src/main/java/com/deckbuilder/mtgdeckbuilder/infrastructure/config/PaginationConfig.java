package com.deckbuilder.mtgdeckbuilder.infrastructure.config;

import com.deckbuilder.apigenerator.openapi.api.model.PageInfoDTO;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Configuration properties for pagination across the application.
 */
@Configuration
@ConfigurationProperties(prefix = "app.pagination")
@Data
public class PaginationConfig {

	/**
	 * Default page size when not specified by client
	 */
	private int defaultPageSize = 20;

	/**
	 * Maximum allowed page size to prevent memory issues
	 */
	private int maxPageSize = 100;

	/**
	 * Minimum page size
	 */
	private int minPageSize = 1;

	/**
	 * Default page number (0-indexed)
	 */
	private int defaultPageNumber = 0;

	/**
	 * Maximum page number (0-indexed), bounding the default maximum offset to 1,000,000 rows.
	 */
	private int maxPageNumber = 10_000;

	/**
	 * Validates and normalizes a page size parameter
	 *
	 * @param pageSize
	 *            the requested page size (can be null)
	 * @return validated page size within bounds
	 */
	public int validatePageSize(Integer pageSize) {
		if (pageSize == null) {
			return this.defaultPageSize;
		}
		return Math.min(Math.max(pageSize, this.minPageSize), this.maxPageSize);
	}

	/**
	 * Validates and normalizes a page number parameter
	 *
	 * @param pageNumber
	 *            the requested page number (can be null)
	 * @return validated page number between zero and the configured maximum
	 */
	public int validatePageNumber(Integer pageNumber) {
		final int requestedPageNumber = pageNumber == null ? this.defaultPageNumber : pageNumber;
		return Math.min(Math.max(requestedPageNumber, 0), Math.max(this.maxPageNumber, 0));
	}

	/**
	 * Keeps count fields within the existing integer API contract instead of wrapping or throwing.
	 */
	public static int toCount(long count) {
		return (int) Math.min(Math.max(count, 0L), Integer.MAX_VALUE);
	}

	/**
	 * Builds the contract page descriptor shared by every paginated endpoint.
	 */
	public static PageInfoDTO pageInfo(int pageNumber, int pageSize, long totalCount) {
		final int boundedTotalCount = toCount(totalCount);
		final int totalPages = pageSize <= 0 ? 0
				: (int) ((boundedTotalCount + (long) pageSize - 1) / pageSize);
		final long nextOffset = ((long) pageNumber + 1) * pageSize;
		return PageInfoDTO.builder()
			.current_page(pageNumber)
			.page_size(pageSize)
			.total_pages(totalPages)
			.has_next_page(nextOffset < boundedTotalCount)
			.has_previous_page(pageNumber > 0)
			.build();
	}
}
