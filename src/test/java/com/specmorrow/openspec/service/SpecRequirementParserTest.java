package com.specmorrow.openspec.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("SpecRequirementParser")
class SpecRequirementParserTest {
    private static final String SPEC = """
            ---
            sidebar_label: Exposure
            ---

            # Exposure Specification

            ## Purpose

            Answers exposure questions
            as at a date.

            ## Requirements

            ### Requirement: `RI-EX-0001` Exposure is answerable as at a date

            The system SHALL answer.

            #### Scenario: As-at query
            - **WHEN** asked
            - **THEN** answered

            #### Scenario: Unknown date
            - **WHEN** no date
            - **THEN** rejected

            ### Requirement: Plain   Heading Without ID

            Body text.
            """;

    @Nested
    @DisplayName("parse")
    class Parse {
        @Test
        @DisplayName("Should index a requirement with an ID by that ID and one without by capability and title")
        void indexesWithAndWithoutId() {
            // Act
            final SpecRequirementParser.Spec spec = SpecRequirementParser.parse("specs/exposure/spec.md", SPEC);

            // Assert
            assertThat(spec.requirements()).hasSize(2);
            final SpecRequirementParser.Requirement first = spec.requirements().get(0);
            assertThat(first.id()).isEqualTo("RI-EX-0001");
            assertThat(first.key()).isEqualTo("RI-EX-0001");
            assertThat(first.title()).isEqualTo("Exposure is answerable as at a date");
            assertThat(first.text()).isEqualTo("The system SHALL answer.");
            assertThat(first.ordinal()).isEqualTo(1);
            assertThat(first.scenarios()).extracting(SpecRequirementParser.Scenario::name)
                    .containsExactly("As-at query", "Unknown date");
            assertThat(first.scenarios().get(0).text()).contains("**THEN** answered");
            final SpecRequirementParser.Requirement second = spec.requirements().get(1);
            assertThat(second.id()).isNull();
            assertThat(second.key()).isEqualTo("exposure#plain heading without id");
            assertThat(second.ordinal()).isEqualTo(2);
        }

        @Test
        @DisplayName("Should read the sidebar label and the first paragraph of the purpose")
        void readsLabelAndPurpose() {
            // Act
            final SpecRequirementParser.Spec spec = SpecRequirementParser.parse("specs/exposure/spec.md", SPEC);

            // Assert
            assertThat(spec.sidebarLabel()).isEqualTo("Exposure");
            assertThat(spec.purpose()).isEqualTo("Answers exposure questions as at a date.");
        }

        @Test
        @DisplayName("Should ignore requirement headings inside fenced code")
        void ignoresFencedHeadings() {
            // Arrange
            final String content = "## Requirements\n### Requirement: Real\nText\n```\n### Requirement: Example\n```\n";

            // Act
            final SpecRequirementParser.Spec spec = SpecRequirementParser.parse("p", content);

            // Assert
            assertThat(spec.requirements()).extracting(SpecRequirementParser.Requirement::title)
                    .containsExactly("Real");
            assertThat(spec.requirements().get(0).text()).contains("### Requirement: Example");
        }

        @Test
        @DisplayName("Should return a null purpose and label when the spec has neither")
        void toleratesMissingPurpose() {
            // Act
            final SpecRequirementParser.Spec spec = SpecRequirementParser.parse("p", "## Requirements\n### Requirement: A\nText\n");

            // Assert
            assertThat(spec.purpose()).isNull();
            assertThat(spec.sidebarLabel()).isNull();
            assertThat(spec.requirements()).hasSize(1);
        }

        @Test
        @DisplayName("Should hash a requirement's whole section so a changed scenario changes the hash")
        void hashesWholeSection() {
            // Act
            final String before = SpecRequirementParser.parse("p", SPEC).requirements().get(0).contentHash();
            final String after = SpecRequirementParser.parse("p", SPEC.replace("answered", "refused")).requirements().get(0).contentHash();

            // Assert
            assertThat(after).isNotEqualTo(before);
        }
    }
}
