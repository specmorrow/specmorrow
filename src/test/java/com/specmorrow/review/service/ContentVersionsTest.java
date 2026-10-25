package com.specmorrow.review.service;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.specmorrow.review.entity.ChangeRequestThread;
import com.specmorrow.review.entity.RequirementDecision;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("ContentVersions")
class ContentVersionsTest {
    private static final String PATH = "specs/billing/spec.md";
    private static final String HEADING = "`SP-B-0001` Bills are totalled";
    private static final Instant DAY1 = Instant.parse("2026-10-01T09:00:00Z");
    private static final Instant DAY2 = Instant.parse("2026-10-02T09:00:00Z");
    private static final Instant DAY3 = Instant.parse("2026-10-03T09:00:00Z");

    @Nested
    @DisplayName("of")
    class Of {
        @Test
        @DisplayName("Should number contents by their earliest decision or thread when a requirement changed between events")
        void numbersByFirstActivity() {
            // Arrange
            final List<RequirementDecision> decisions = List.of(decision("b", DAY2, null, null), decision("a", DAY1, null, null));
            final List<ChangeRequestThread> threads = List.of(thread("b", DAY2));
            // Act
            final ContentVersions versions = ContentVersions.of(decisions, threads, Map.of(List.of(PATH, HEADING), "b"));
            // Assert
            assertThat(versions.of(PATH, HEADING, "a")).isEqualTo(1);
            assertThat(versions.of(PATH, HEADING, "b")).isEqualTo(2);
        }

        @Test
        @DisplayName("Should give current content the next number when nobody acted on it")
        void numbersUntouchedCurrentText() {
            // Arrange
            final List<RequirementDecision> decisions = List.of(decision("a", DAY1, null, null), decision("b", DAY2, null, null));
            // Act
            final ContentVersions versions = ContentVersions.of(decisions, List.of(), Map.of(List.of(PATH, HEADING), "c"));
            // Assert
            assertThat(versions.of(PATH, HEADING, "c")).isEqualTo(3);
            assertThat(versions.hashes(PATH, HEADING)).containsExactly("a", "b", "c");
            assertThat(versions.firstRecordedAt(PATH, HEADING, "c")).isNull();
        }

        @Test
        @DisplayName("Should order an imported decision by its original time when it predates recorded decisions")
        void ordersImportsByOriginalTime() {
            // Arrange
            final List<RequirementDecision> decisions = List.of(decision("b", DAY2, null, null), decision("a", DAY3, DAY1, null));
            // Act
            final ContentVersions versions = ContentVersions.of(decisions, List.of(), Map.of());
            // Assert
            assertThat(versions.of(PATH, HEADING, "a")).isEqualTo(1);
            assertThat(versions.firstRecordedAt(PATH, HEADING, "a")).isEqualTo(DAY1);
        }

        @Test
        @DisplayName("Should keep a carried-forward decision on the current text's number when its original time is older")
        void carriedForwardKeepsCurrentNumber() {
            // Arrange
            final List<RequirementDecision> decisions = List.of(decision("a", DAY1, DAY1, null), decision("b", DAY3, DAY1, "a"));
            // Act
            final ContentVersions versions = ContentVersions.of(decisions, List.of(), Map.of(List.of(PATH, HEADING), "b"));
            // Assert
            assertThat(versions.of(PATH, HEADING, "a")).isEqualTo(1);
            assertThat(versions.of(PATH, HEADING, "b")).isEqualTo(2);
        }

        @Test
        @DisplayName("Should number a requirement without activity along its archived changes' prior and modified texts")
        void numbersArchivedTexts() {
            // Arrange
            final List<ContentVersions.Archived> archived = List.of(archived("a", "one", DAY1, 0), archived("b", "two", DAY1, 1),
                    archived("b", "two", DAY2, 2), archived("c", "three", DAY2, 3));
            // Act
            final ContentVersions versions = ContentVersions.of(List.of(), List.of(), Map.of(List.of(PATH, HEADING), "c"), archived, Map.of(List.of(PATH, HEADING), "three"));
            // Assert
            assertThat(versions.hashes(PATH, HEADING)).containsExactly("a", "b", "c");
            assertThat(versions.firstRecordedAt(PATH, HEADING, "a")).isNull();
        }

        @Test
        @DisplayName("Should give a rewrapped archived text the number of the text with the same words")
        void sharesRewrappedText() {
            // Arrange
            final List<ContentVersions.Archived> archived = List.of(archived("a", "one", DAY1, 0), archived("wrapped", "two", DAY1, 1));
            // Act
            final ContentVersions versions = ContentVersions.of(List.of(), List.of(), Map.of(List.of(PATH, HEADING), "current"), archived, Map.of(List.of(PATH, HEADING), "two"));
            // Assert
            assertThat(versions.hashes(PATH, HEADING)).containsExactly("a", "current");
        }

        @Test
        @DisplayName("Should place a decision between two archived changes by its time")
        void interleavesEvents() {
            // Arrange
            final List<ContentVersions.Archived> archived = List.of(archived("a", "one", DAY1, 0), archived("c", "three", DAY3, 1));
            // Act
            final ContentVersions versions = ContentVersions.of(List.of(decision("b", DAY2, null, null)), List.of(), Map.of(), archived, Map.of());
            // Assert
            assertThat(versions.hashes(PATH, HEADING)).containsExactly("a", "b", "c");
        }

        @Test
        @DisplayName("Should return zero when the content is unknown")
        void unknownContent() {
            // Act
            final ContentVersions versions = ContentVersions.of(List.of(), List.of(), Map.of());
            // Assert
            assertThat(versions.of(PATH, HEADING, "x")).isZero();
            assertThat(versions.hashes(PATH, HEADING)).isEmpty();
        }
    }

    private static RequirementDecision decision(final String hash, final Instant createdAt, final Instant external, final String carriedFrom) {
        final RequirementDecision decision = mock(RequirementDecision.class);
        when(decision.getPath()).thenReturn(PATH);
        when(decision.getRequirement()).thenReturn(HEADING);
        when(decision.getContentHash()).thenReturn(hash);
        when(decision.getCreatedAt()).thenReturn(createdAt);
        when(decision.getExternalDecidedAt()).thenReturn(external);
        when(decision.getCarriedFromHash()).thenReturn(carriedFrom);
        return decision;
    }

    private static ContentVersions.Archived archived(final String hash, final String words, final Instant at, final int order) {
        return new ContentVersions.Archived(PATH, HEADING, hash, words, at, order);
    }

    private static ChangeRequestThread thread(final String hash, final Instant createdAt) {
        final ChangeRequestThread thread = mock(ChangeRequestThread.class);
        when(thread.getPath()).thenReturn(PATH);
        when(thread.getRequirement()).thenReturn(HEADING);
        when(thread.getContentHash()).thenReturn(hash);
        when(thread.getCreatedAt()).thenReturn(createdAt);
        return thread;
    }
}
