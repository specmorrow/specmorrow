package com.specmorrow.common.entity;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("DeletedReason")
class DeletedReasonTest {

    @Nested
    @DisplayName("supportedValues")
    class SupportedValues {
        @Test
        @DisplayName("Should expose only the deletion reasons defined by the persistence contract")
        void exposesSupportedReasons() {
            // Arrange
            final Set<String> expected =
                    Set.of("RIGHT_OF_ERASURE", "ARCHIVED", "TEST_DATA", "OTHER");

            // Act
            final Set<String> actual =
                    Arrays.stream(DeletedReason.values())
                            .map(Enum::name)
                            .collect(Collectors.toSet());

            // Assert
            assertThat(actual).isEqualTo(expected);
        }
    }
}
