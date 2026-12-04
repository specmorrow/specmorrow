package com.specmorrow.review.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ChangeRequestThreadMutationService")
class ChangeRequestThreadMutationServiceTest {

    @Nested
    @DisplayName("updateStatus")
    class UpdateStatus {
        @ParameterizedTest(name = "{0} -> {1} allowed: {2}")
        @CsvSource({
            "OPEN, ADDRESSED, true", "OPEN, RESOLVED, true", "OPEN, OPEN, false",
            "ADDRESSED, RESOLVED, true", "ADDRESSED, OPEN, true", "ADDRESSED, ADDRESSED, false",
            "RESOLVED, OPEN, true", "RESOLVED, ADDRESSED, false", "RESOLVED, RESOLVED, false"})
        @DisplayName("Should allow exactly the SP-C-0005 lifecycle transitions when a status changes")
        void followsLifecycle(final String from, final String to, final boolean expected) {
            // Act
            final boolean allowed = ChangeRequestThreadMutationService.allowed(from, to);
            // Assert
            assertThat(allowed).isEqualTo(expected);
        }
    }
}
