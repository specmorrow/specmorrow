package com.specmorrow.review.service;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import com.specmorrow.dto.DecisionImportRecord;
import com.specmorrow.dto.DecisionImportRecordResultDto.ClassificationEnum;
import com.specmorrow.dto.DecisionImportRecordResultDto.DecisionEnum;
import com.specmorrow.dto.RequirementReviewDto;
import com.specmorrow.review.entity.RequirementDecision;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("DecisionImportClassifier")
class DecisionImportClassifierTest {
    @Nested
    @DisplayName("artifactHash")
    class ArtifactHash {
        @Test
        @DisplayName("Should hash the section without its heading line, trimmed, to 12 hex characters")
        void hashesBodyOnly() {
            // Arrange
            final String section = "### Requirement: `SA-T-0001` First\n\nThe system SHALL work.\n#### Scenario: Works\n";
            // Act
            final String hash = DecisionImportClassifier.artifactHash(section);
            // Assert
            assertThat(hash).isEqualTo("8f1c40d935d8");
        }

        @Test
        @DisplayName("Should hash an empty body when the section is only a heading")
        void hashesHeadingOnly() {
            // Arrange / Act
            final String hash = DecisionImportClassifier.artifactHash("### Requirement: `SA-T-0001` First");
            // Assert
            assertThat(hash).isEqualTo("e3b0c44298fc");
        }
    }

    @Nested
    @DisplayName("carryForward")
    class CarryForward {
        private static final Instant AT = Instant.parse("2026-09-30T08:00:00Z");
        private final DecisionImportClassifier.Target current = target("current");
        private final DecisionImportClassifier.Target earlier = target("earlier");

        @Test
        @DisplayName("Should carry the later of two records with equal times forward and keep the other on its earlier text")
        void tiesGoToTheLaterRecord() {
            // Arrange
            final List<DecisionImportClassifier.Row> rows = List.of(historical(DecisionEnum.APPROVED), historical(DecisionEnum.REJECTED));
            // Act
            final List<DecisionImportClassifier.Row> result = DecisionImportClassifier.carryForward(rows, Map.of("SA-B-0001", List.of(current)), List.of());
            // Assert
            assertThat(result.get(0).carriedFrom()).isNull();
            assertThat(result.get(0).target()).isEqualTo(earlier);
            assertThat(result.get(1).carriedFrom()).isEqualTo(earlier);
            assertThat(result.get(1).target()).isEqualTo(current);
            assertThat(result.get(1).classification()).isEqualTo(ClassificationEnum.HISTORICAL);
        }

        @Test
        @DisplayName("Should copy an earlier import on old text, and leave imports on current text or already carried alone")
        void carriesEarlierImports() {
            // Arrange
            final RequirementDecision old = stored("earlier", null);
            final List<DecisionImportClassifier.Row> rows = List.of(imported("SA-B-0001", old), imported("SA-B-0002", stored("current", null)),
                    historicalFor("SA-B-0003"), imported("SA-B-0003", stored("current", "earlier")));
            final Map<String, List<DecisionImportClassifier.Target>> targets = Map.of("SA-B-0001", List.of(current), "SA-B-0002", List.of(current), "SA-B-0003", List.of(current));
            // Act
            final List<DecisionImportClassifier.Row> result = DecisionImportClassifier.carryForward(rows, targets, List.of());
            // Assert
            assertThat(result.get(0).classification()).isEqualTo(ClassificationEnum.ALREADY_IMPORTED);
            assertThat(result.get(0).carriedFrom().anchor().getContentHash()).isEqualTo("earlier");
            assertThat(result.get(1).carriedFrom()).isNull();
            assertThat(result.get(2).carriedFrom()).isNull();
            assertThat(result.get(3).carriedFrom()).isNull();
        }

        private DecisionImportClassifier.Row imported(final String id, final RequirementDecision stored) {
            final DecisionImportRecord record = new DecisionImportRecord().requirementId(id).reviewedAt(AT.plusSeconds(60));
            final DecisionImportClassifier.Outcome outcome = new DecisionImportClassifier.Outcome(DecisionEnum.APPROVED, "Ada", AT.plusSeconds(60), null, "hash", null, null);
            return new DecisionImportClassifier.Row(record, ClassificationEnum.ALREADY_IMPORTED, current, outcome, List.of(), null, null, stored);
        }

        private DecisionImportClassifier.Row historicalFor(final String id) {
            final DecisionImportClassifier.Row row = historical(DecisionEnum.REJECTED);
            return new DecisionImportClassifier.Row(row.record().requirementId(id), row.classification(), row.target(), row.outcome(), List.of(), null, null, null);
        }

        private static RequirementDecision stored(final String hash, final String carriedFrom) {
            final RequirementDecision decision = new RequirementDecision(null, 1, "specs/billing/spec.md", "`SA-B-0001` Invoice", hash, "APPROVED", "sub-a");
            decision.setCarriedFromHash(carriedFrom);
            return decision;
        }

        private DecisionImportClassifier.Row historical(final DecisionEnum decision) {
            final DecisionImportRecord record = new DecisionImportRecord().requirementId("SA-B-0001").reviewedAt(AT);
            final DecisionImportClassifier.Outcome outcome = new DecisionImportClassifier.Outcome(decision, "Ada", AT, "Note", "hash", null, null);
            return new DecisionImportClassifier.Row(record, ClassificationEnum.HISTORICAL, earlier, outcome, List.of(), null, null, null);
        }

        private static DecisionImportClassifier.Target target(final String hash) {
            return new DecisionImportClassifier.Target("specs/billing",
                    new RequirementReviewDto().path("specs/billing/spec.md").requirement("`SA-B-0001` Invoice").contentHash(hash), "text " + hash);
        }
    }

    @Nested
    @DisplayName("outcome")
    class OutcomeOf {
        @Test
        @DisplayName("Should keep a note of 20000 characters in full")
        void keepsNoteAtLimit() {
            // Arrange
            final String note = "a".repeat(DecisionImportClassifier.TEXT_LENGTH);
            // Act
            final DecisionImportClassifier.Outcome outcome = DecisionImportClassifier.outcome(changeRequest(note));
            // Assert
            assertThat(outcome).isNotNull();
            assertThat(outcome.reason()).isEqualTo(note);
        }

        @Test
        @DisplayName("Should treat a record whose note exceeds 20000 characters as invalid")
        void rejectsNoteOverLimit() {
            // Arrange / Act
            final DecisionImportClassifier.Outcome outcome = DecisionImportClassifier.outcome(changeRequest("a".repeat(20001)));
            // Assert
            assertThat(outcome).isNull();
        }

        private static DecisionImportRecord changeRequest(final String note) {
            return new DecisionImportRecord().requirementId("SA-B-0001").status("change_requested").reviewedBy("Ada")
                    .reviewedAt(Instant.parse("2026-09-30T08:00:00Z")).note(note);
        }
    }
}
