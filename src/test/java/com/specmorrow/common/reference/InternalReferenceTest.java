package com.specmorrow.common.reference;

import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Internal references")
class InternalReferenceTest {
    private static final Instant CREATED_AT = Instant.parse("2020-01-01T00:00:00Z");

    @Nested
    @DisplayName("generate")
    class Generate {
        @Test
        @DisplayName("Should produce the documented project layout for a known input")
        void usesProjectLayout() {
            // Act
            final String ref =
                    InternalReferenceGenerator.generate(ReferenceType.PROJECT, CREATED_AT, 1L);

            // Assert
            assertThat(ref).hasSize(20).startsWith("10200101000000001");
            assertThat(InternalReferenceFormat.isWellFormed(ref)).isTrue();
        }

        @Test
        @DisplayName("Should retain only the rightmost nine identifier digits")
        void truncatesLongIdentifier() {
            // Act
            final String longId =
                    InternalReferenceGenerator.generate(
                            ReferenceType.PROJECT, CREATED_AT, 11_000_000_001L);
            final String shortId =
                    InternalReferenceGenerator.generate(ReferenceType.PROJECT, CREATED_AT, 1L);

            // Assert
            assertThat(longId).isEqualTo(shortId);
        }
    }

    @Nested
    @DisplayName("isWellFormed")
    class IsWellFormed {
        @Test
        @DisplayName("Should reject an altered check digit and malformed text")
        void rejectsMalformedReference() {
            // Arrange
            final String ref =
                    InternalReferenceGenerator.generate(ReferenceType.REVIEW, CREATED_AT, 42L);
            final String wrongDigit = ref.endsWith("0") ? "1" : "0";

            // Act / Assert
            assertThat(
                            InternalReferenceFormat.isWellFormed(
                                    ref.substring(0, ref.length() - 1) + wrongDigit))
                    .isFalse();
            assertThat(InternalReferenceFormat.isWellFormed("not-a-reference")).isFalse();
            assertThat(InternalReferenceFormat.isWellFormed(null)).isFalse();
        }
    }
}
