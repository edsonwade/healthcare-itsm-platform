package com.itsupport.commandcenter.shared.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

class PageResponseTest {

    @Test
    void shouldCopyPagingMetadataFromTheSpringPage() {
        PageImpl<String> page = new PageImpl<>(List.of("a", "b"), PageRequest.of(1, 2), 5);

        PageResponse<String> response = PageResponse.from(page);

        assertThat(response.content()).containsExactly("a", "b");
        assertThat(response.page()).isEqualTo(1);
        assertThat(response.size()).isEqualTo(2);
        assertThat(response.totalElements()).isEqualTo(5);
        assertThat(response.totalPages()).isEqualTo(3);
    }

    @Test
    void shouldMapEveryItemWithTheGivenMapper() {
        PageImpl<Integer> page = new PageImpl<>(List.of(1, 2, 3), PageRequest.of(0, 10), 3);

        PageResponse<String> response = PageResponse.from(page, n -> "#" + n);

        assertThat(response.content()).containsExactly("#1", "#2", "#3");
        assertThat(response.totalPages()).isEqualTo(1);
    }

    @Test
    void shouldReturnAnEmptyPageWithZeroTotals() {
        PageImpl<String> page = new PageImpl<>(List.of(), PageRequest.of(0, 20), 0);

        PageResponse<String> response = PageResponse.from(page);

        assertThat(response.content()).isEmpty();
        assertThat(response.totalElements()).isZero();
        assertThat(response.totalPages()).isZero();
    }

    @Test
    void shouldNotExposeTheCallersMutableList() {
        List<String> items = new ArrayList<>(List.of("a"));
        PageResponse<String> response = new PageResponse<>(items, 0, 1, 1, 1);

        items.add("b");

        assertThat(response.content()).containsExactly("a");
        assertThatThrownBy(() -> response.content().add("c")).isInstanceOf(UnsupportedOperationException.class);
    }
}
