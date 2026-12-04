package com.specmorrow.openspec.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ScenarioRedaction")
class ScenarioRedactionTest {
    @Nested
    @DisplayName("requirementsOnly")
    class RequirementsOnly {
        @Test
        @DisplayName("Should retain requirements while withholding scenario headings and steps")
        void removesScenarios() {
            // Arrange
            final String content = "### Requirement: First\nMust work\n#### Scenario: Secret\n- THEN private\n### Internal heading\nMore private steps\n### Requirement: Second\nMust also work";
            // Act
            final String redacted = ScenarioRedaction.requirementsOnly(content);
            // Assert
            assertThat(redacted).contains("First", "Second", "Must work").doesNotContain("Secret", "private", "Internal heading");
        }
    }
}
