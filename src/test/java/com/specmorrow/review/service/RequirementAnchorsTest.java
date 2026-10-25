package com.specmorrow.review.service;

import java.util.List;

import com.specmorrow.dto.OpenSpecSnapshotFileDto;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("RequirementAnchors")
class RequirementAnchorsTest {
    @Nested
    @DisplayName("parse")
    class Parse {
        @Test
        @DisplayName("Should ignore examples and non-delta sections when counting requirement anchors")
        void ignoresExamples() {
            // Arrange
            final OpenSpecSnapshotFileDto file = new OpenSpecSnapshotFileDto().path("changes/demo/specs/a/spec.md")
                    .content("## ADDED Requirements\n### Requirement: First\nText\n```\n### Requirement: Example\n```\n## Notes\n### Requirement: Ignored\n## MODIFIED Requirements\n### Requirement: Second\nText");
            // Act
            final List<RequirementAnchors.Anchor> anchors = RequirementAnchors.parse(file);
            // Assert
            assertThat(anchors).extracting(RequirementAnchors.Anchor::requirement).containsExactly("First", "Second");
        }

        @Test
        @DisplayName("Should retain an unchanged anchor hash when another requirement changes")
        void hashesSectionsIndependently() {
            // Arrange
            final OpenSpecSnapshotFileDto file = new OpenSpecSnapshotFileDto().path("changes/demo/specs/a/spec.md")
                    .content("## ADDED Requirements\n### Requirement: First\nOriginal\n### Requirement: Second\nUnchanged");
            final String hash = RequirementAnchors.parse(file).get(1).contentHash();
            file.setContent(file.getContent().replace("Original", "Changed"));
            // Act
            final List<RequirementAnchors.Anchor> anchors = RequirementAnchors.parse(file);
            // Assert
            assertThat(anchors.get(1).contentHash()).isEqualTo(hash);
        }
    
        @Test
        @DisplayName("Should take every baseline requirement outside fences whatever its section")
        void parsesBaseline() {
            // Arrange
            final OpenSpecSnapshotFileDto file = new OpenSpecSnapshotFileDto().path("specs/a/spec.md")
                    .content("# A\n## Purpose\n### Requirement: Early\nText\n## Requirements\n### Requirement: First\nText\n```\n### Requirement: Example\n```\n### Requirement: Second\nMore");
            // Act
            final List<RequirementAnchors.Anchor> anchors = RequirementAnchors.parseBaseline(file);
            // Assert
            assertThat(anchors).extracting(RequirementAnchors.Anchor::requirement).containsExactly("Early", "First", "Second");
            assertThat(RequirementAnchors.parse(file)).isEmpty();
        }

        @Test
        @DisplayName("Should name each delta section's operation and hash its text like the baseline does")
        void namesOperations() {
            // Arrange
            final OpenSpecSnapshotFileDto delta = new OpenSpecSnapshotFileDto().path("changes/demo/specs/a/spec.md")
                    .content("## ADDED Requirements\n### Requirement: First\nText\n## Modified Requirements\n### Requirement: Second\nMore\n## REMOVED Requirements\n### Requirement: Third\n**Reason**: gone");
            final OpenSpecSnapshotFileDto baseline = new OpenSpecSnapshotFileDto().path("specs/a/spec.md")
                    .content("# A\n## Requirements\n### Requirement: Second\nMore\n");
            // Act
            final List<RequirementAnchors.Anchor> anchors = RequirementAnchors.parse(delta);
            // Assert
            assertThat(anchors).extracting(RequirementAnchors.Anchor::operation).containsExactly("ADDED", "MODIFIED", "REMOVED");
            assertThat(anchors.get(1).contentHash()).isEqualTo(RequirementAnchors.parseBaseline(baseline).getFirst().contentHash());
            assertThat(RequirementAnchors.parseBaseline(baseline).getFirst().operation()).isNull();
        }
    }
}
