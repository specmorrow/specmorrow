package com.specmorrow.openspec.service;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("DeltaParser")
class DeltaParserTest {
    private static final String PATH = "openspec/changes/demo/specs/mem/policy/spec.md";

    @Nested
    @DisplayName("parse")
    class Parse {
        @Test
        @DisplayName("Should return an operation for each added, modified and removed requirement")
        void readsEachOperation() {
            // Arrange
            final String delta = """
                    ## ADDED Requirements
                    ### Requirement: `MEM-PO-0009` New thing
                    Text A

                    ## MODIFIED Requirements
                    ### Requirement: Existing   title
                    Text B

                    ## REMOVED Requirements
                    ### Requirement: `MEM-PO-0002` Old thing
                    **Reason**: gone
                    """;

            // Act
            final List<DeltaParser.Operation> operations = DeltaParser.parse(PATH, delta);

            // Assert
            assertThat(operations).extracting(DeltaParser.Operation::type)
                    .containsExactly(DeltaParser.Type.ADDED, DeltaParser.Type.MODIFIED, DeltaParser.Type.REMOVED);
            assertThat(operations).extracting(DeltaParser.Operation::key)
                    .containsExactly("MEM-PO-0009", "mem/policy#existing title", "MEM-PO-0002");
            assertThat(operations).extracting(DeltaParser.Operation::capability).containsOnly("mem/policy");
            assertThat(operations.get(0).text()).contains("Text A");
        }

        @Test
        @DisplayName("Should read a rename from its FROM and TO lines")
        void readsRename() {
            // Arrange
            final String delta = """
                    ## RENAMED Requirements
                    - FROM: `### Requirement: `MEM-PO-0003` Old name`
                    - TO: `### Requirement: `MEM-PO-0003` New name`
                    """;

            // Act
            final List<DeltaParser.Operation> operations = DeltaParser.parse(PATH, delta);

            // Assert
            assertThat(operations).hasSize(1);
            assertThat(operations.get(0).type()).isEqualTo(DeltaParser.Type.RENAMED);
            assertThat(operations.get(0).title()).isEqualTo("Old name");
            assertThat(operations.get(0).newTitle()).isEqualTo("New name");
        }

        @Test
        @DisplayName("Should rename a requirement without an ID by its title")
        void readsRenameWithoutId() {
            // Arrange
            final String delta = "## RENAMED Requirements\n- FROM: `### Requirement: Old`\n- TO: `### Requirement: New`\n";

            // Act
            final DeltaParser.Operation rename = DeltaParser.parse(PATH, delta).getFirst();

            // Assert
            assertThat(rename.key()).isEqualTo("mem/policy#old");
            assertThat(rename.newKey()).isEqualTo("mem/policy#new");
        }

        @Test
        @DisplayName("Should ignore requirement headings inside fenced code and in other sections")
        void ignoresFencesAndOtherSections() {
            // Arrange
            final String delta = "## ADDED Requirements\n### Requirement: Real\nText\n```\n### Requirement: Example\n```\n## Notes\n### Requirement: Ignored\n";

            // Act
            final List<DeltaParser.Operation> operations = DeltaParser.parse(PATH, delta);

            // Assert
            assertThat(operations).extracting(DeltaParser.Operation::title).containsExactly("Real");
        }
    }

    @Nested
    @DisplayName("capability")
    class Capability {
        @Test
        @DisplayName("Should name the capability from the path of a baseline or delta spec")
        void namesCapability() {
            // Assert
            assertThat(DeltaParser.capability("specs/review/spec.md")).isEqualTo("review");
            assertThat(DeltaParser.capability("openspec/changes/x/specs/mem/policy/spec.md")).isEqualTo("mem/policy");
            assertThat(DeltaParser.capability("specs/spec.md")).isEqualTo("specs/spec.md");
            assertThat(DeltaParser.capability("specs//spec.md")).isEqualTo("specs//spec.md");
        }
    }
}
