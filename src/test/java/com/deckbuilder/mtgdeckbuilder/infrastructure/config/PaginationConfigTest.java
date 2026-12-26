package com.deckbuilder.mtgdeckbuilder.infrastructure.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Pagination Config Tests")
class PaginationConfigTest {

    private final PaginationConfig config = new PaginationConfig();

    @Test
    @DisplayName("Should expose the documented defaults")
    void shouldExposeDefaults() {
        assertThat(this.config.getDefaultPageSize()).isEqualTo(20);
        assertThat(this.config.getMaxPageSize()).isEqualTo(100);
        assertThat(this.config.getMinPageSize()).isEqualTo(1);
        assertThat(this.config.getDefaultPageNumber()).isZero();
        assertThat(this.config.getMaxPageNumber()).isEqualTo(10_000);
    }

    @Test
    @DisplayName("Should use the default page size when none is requested")
    void shouldUseDefaultPageSize() {
        assertThat(this.config.validatePageSize(null)).isEqualTo(20);
    }

    @Test
    @DisplayName("Should clamp the page size to the configured range")
    void shouldClampPageSize() {
        assertThat(this.config.validatePageSize(0)).isEqualTo(1);
        assertThat(this.config.validatePageSize(-7)).isEqualTo(1);
        assertThat(this.config.validatePageSize(42)).isEqualTo(42);
        assertThat(this.config.validatePageSize(101)).isEqualTo(100);
        assertThat(this.config.validatePageSize(Integer.MAX_VALUE)).isEqualTo(100);
    }

    @Test
    @DisplayName("Should clamp page numbers to the configured range")
    void shouldValidatePageNumber() {
        assertThat(this.config.validatePageNumber(null)).isZero();
        assertThat(this.config.validatePageNumber(-3)).isZero();
        assertThat(this.config.validatePageNumber(0)).isZero();
        assertThat(this.config.validatePageNumber(5)).isEqualTo(5);
        assertThat(this.config.validatePageNumber(10_001)).isEqualTo(10_000);
        assertThat(this.config.validatePageNumber(Integer.MAX_VALUE)).isEqualTo(10_000);
    }

    @Test
    @DisplayName("Should not overflow has_next_page on very large page numbers")
    void shouldNotOverflowHasNextPage() {
        assertThat(PaginationConfig.pageInfo(21_474_838, 100, 0).getHas_next_page()).isFalse();
        assertThat(PaginationConfig.pageInfo(21_474_838, 100, 50).getHas_next_page()).isFalse();
        assertThat(PaginationConfig.pageInfo(Integer.MAX_VALUE, 100, 1_000).getHas_next_page()).isFalse();
        assertThat(PaginationConfig.pageInfo(0, 100, 101).getHas_next_page()).isTrue();
    }

    @Test
    @DisplayName("Should cap long result counts at the integer API limit")
    void shouldCapLongResultCounts() {
        assertThat(PaginationConfig.toCount(Integer.MAX_VALUE + 1L)).isEqualTo(Integer.MAX_VALUE);
        assertThat(PaginationConfig.pageInfo(0, 100, Integer.MAX_VALUE + 1L).getTotal_pages())
                .isEqualTo(21_474_837);
        assertThat(PaginationConfig.pageInfo(10_000, 100, Integer.MAX_VALUE + 1L).getHas_next_page()).isTrue();
    }

    @Test
    @DisplayName("Should honour overridden bounds")
    void shouldHonourOverriddenBounds() {
        this.config.setDefaultPageSize(5);
        this.config.setMinPageSize(2);
        this.config.setMaxPageSize(10);
        this.config.setDefaultPageNumber(3);
        this.config.setMaxPageNumber(8);

        assertThat(this.config.validatePageSize(null)).isEqualTo(5);
        assertThat(this.config.validatePageSize(1)).isEqualTo(2);
        assertThat(this.config.validatePageSize(50)).isEqualTo(10);
        assertThat(this.config.validatePageNumber(null)).isEqualTo(3);
        assertThat(this.config.validatePageNumber(9)).isEqualTo(8);
        this.config.setDefaultPageNumber(9);
        assertThat(this.config.validatePageNumber(null)).isEqualTo(8);
    }
}
