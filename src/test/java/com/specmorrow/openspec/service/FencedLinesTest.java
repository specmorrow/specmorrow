package com.specmorrow.openspec.service;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("FencedLines")
class FencedLinesTest {
    @Nested
    @DisplayName("scan")
    class Scan {
        @Test
        @DisplayName("Should mark a fence, its content and its closing line as code")
        void marksFencedLines() {
            // Act
            final List<FencedLines.Line> lines = FencedLines.scan("a\n```\n### Requirement: X\n```\nb");

            // Assert
            assertThat(lines).extracting(FencedLines.Line::code).containsExactly(false, true, true, true, false);
        }

        @Test
        @DisplayName("Should keep a longer fence open until a fence at least as long closes it")
        void needsMatchingFence() {
            // Act
            final List<FencedLines.Line> lines = FencedLines.scan("````\n```\n### Requirement: X\n````\nb");

            // Assert
            assertThat(lines).extracting(FencedLines.Line::code).containsExactly(true, true, true, true, false);
        }
    }
}
