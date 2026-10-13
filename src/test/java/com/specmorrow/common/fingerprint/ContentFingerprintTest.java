package com.specmorrow.common.fingerprint;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ContentFingerprint")
class ContentFingerprintTest {

    @Nested
    @DisplayName("canonicalize")
    class Canonicalize {
        @Test
        @DisplayName("Should distinguish null from empty and preserve field order")
        void separatesNullAndOrder() {
            // Act / Assert
            assertThat(ContentFingerprint.canonicalize("a", null))
                    .isNotEqualTo(ContentFingerprint.canonicalize("a", ""));
            assertThat(ContentFingerprint.canonicalize("a", "b"))
                    .isNotEqualTo(ContentFingerprint.canonicalize("b", "a"));
        }
    }

    @Nested
    @DisplayName("sha256Hex")
    class Sha256Hex {
        @Test
        @DisplayName("Should return a stable full-width digest for the same tuple")
        void hashesDeterministically() {
            // Act
            final String digest = ContentFingerprint.sha256Hex("a", null, "b");

            // Assert
            assertThat(digest).matches("[0-9a-f]{64}");
            assertThat(digest).isEqualTo(ContentFingerprint.sha256Hex("a", null, "b"));
        }
    }

    @Nested
    @DisplayName("hmacSha256Hex")
    class HmacSha256Hex {
        @Test
        @DisplayName("Should produce a stable digest that changes with its pepper")
        void usesThePepper() {
            // Act
            final String digest = ContentFingerprint.hmacSha256Hex("pepper-a", "subject");

            // Assert
            assertThat(digest).matches("[0-9a-f]{64}");
            assertThat(digest).isEqualTo(ContentFingerprint.hmacSha256Hex("pepper-a", "subject"));
            assertThat(digest)
                    .isNotEqualTo(ContentFingerprint.hmacSha256Hex("pepper-b", "subject"));
        }
    }
}
