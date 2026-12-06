package com.specmorrow.common.reference;

import java.util.OptionalInt;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ChangeRequestNumber")
class ChangeRequestNumberTest {
    @Nested
    @DisplayName("format")
    class Format {
        @Test
        @DisplayName("Should pad to four digits and keep more digits when the number is larger")
        void pads() {
            // Act / Assert
            assertThat(ChangeRequestNumber.format(42)).isEqualTo("CR-0042");
            assertThat(ChangeRequestNumber.format(12345)).isEqualTo("CR-12345");
        }
    }

    @Nested
    @DisplayName("parse")
    class Parse {
        @ParameterizedTest
        @ValueSource(strings = {"CR-0042", "cr-0042", "Cr-42", "0042", "42", " CR-42 ", "CR-000042"})
        @DisplayName("Should read the number whatever the case, prefix or padding")
        void loose(final String written) {
            // Act
            final OptionalInt number = ChangeRequestNumber.parse(written);

            // Assert
            assertThat(number).hasValue(42);
        }

        @ParameterizedTest
        @ValueSource(strings = {"", " ", "CR-", "CR-0", "0", "CR-4x", "CR--1", "-1", "CR-1 OR 1=1", "1234567890", "٤٢", "CR-42\nCR-43"})
        @DisplayName("Should read nothing when the text is not a change request number")
        void rejects(final String written) {
            // Act / Assert
            assertThat(ChangeRequestNumber.parse(written)).isEmpty();
        }

        @Test
        @DisplayName("Should read nothing for null")
        void rejectsNull() {
            // Act / Assert
            assertThat(ChangeRequestNumber.parse(null)).isEmpty();
        }
    }
}
