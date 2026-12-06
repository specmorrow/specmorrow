package com.specmorrow.openspec.service;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ResponseBudget")
class ResponseBudgetTest {
    @Nested
    @DisplayName("slice")
    class Slice {
        private final List<Integer> sizes = List.of(40, 40, 40);

        @Test
        @DisplayName("Should return everything and no continuation when the items fit exactly")
        void fitsAtTheLimit() {
            // Act
            final ResponseBudget.Slice<Integer> result = ResponseBudget.slice(List.of(50, 50), 0, Integer::intValue, 100);

            // Assert
            assertThat(result.items()).containsExactly(50, 50);
            assertThat(result.partial()).isFalse();
            assertThat(result.next()).isNull();
        }

        @Test
        @DisplayName("Should return everything when the items are below the limit")
        void fitsBelowTheLimit() {
            // Act
            final ResponseBudget.Slice<Integer> result = ResponseBudget.slice(sizes, 0, Integer::intValue, 1000);

            // Assert
            assertThat(result.items()).hasSize(3);
            assertThat(result.partial()).isFalse();
        }

        @Test
        @DisplayName("Should cut at the limit, mark the result partial and give the position to continue from")
        void cutsOverTheLimit() {
            // Act
            final ResponseBudget.Slice<Integer> first = ResponseBudget.slice(sizes, 0, Integer::intValue, 100);
            final ResponseBudget.Slice<Integer> rest = ResponseBudget.slice(sizes, first.next(), Integer::intValue, 100);

            // Assert
            assertThat(first.items()).hasSize(2);
            assertThat(first.partial()).isTrue();
            assertThat(first.next()).isEqualTo(2);
            assertThat(rest.items()).hasSize(1);
            assertThat(rest.partial()).isFalse();
        }

        @Test
        @DisplayName("Should still return a single item that is larger than the limit so a read makes progress")
        void returnsOversizedItemAlone() {
            // Act
            final ResponseBudget.Slice<Integer> result = ResponseBudget.slice(List.of(500, 10), 0, Integer::intValue, 100);

            // Assert
            assertThat(result.items()).containsExactly(500);
            assertThat(result.next()).isEqualTo(1);
        }
    }
}
