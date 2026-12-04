package com.specmorrow.review.service;

import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.specmorrow.review.entity.ChangeRequestThread;
import com.specmorrow.review.entity.RequirementDecision;

/**
 * Numbers each distinct content of a requirement along one timeline of archived changes' prior and added or modified
 * texts and the earliest decision or thread per content; content in the snapshot without either gets the next number
 * (SP-RV-0035). Callers pass decisions and threads of one project, repository and source.
 */
final class ContentVersions {
    private final Map<List<String>, Map<String, Integer>> numbers = new HashMap<>();
    private final Map<List<String>, Map<String, Instant>> earliest = new HashMap<>();

    private ContentVersions() { }

    /** A requirement's text in an archived change: its prior spec or its delta; {@code order} sorts entries of one archive date. */
    record Archived(String path, String requirement, String hash, String words, Instant at, int order) { }

    /** @param current the snapshot's content hash per {@code List.of(path, requirement)} */
    static ContentVersions of(final List<RequirementDecision> decisions, final List<ChangeRequestThread> threads, final Map<List<String>, String> current) {
        return of(decisions, threads, current, List.of(), Map.of());
    }

    /** @param currentWords the snapshot's content with whitespace collapsed per {@code List.of(path, requirement)} */
    static ContentVersions of(final List<RequirementDecision> decisions, final List<ChangeRequestThread> threads, final Map<List<String>, String> current,
            final List<Archived> archived, final Map<List<String>, String> currentWords) {
        final ContentVersions versions = new ContentVersions();
        final Map<List<String>, Map<String, Instant>> earliest = versions.earliest;
        for (final RequirementDecision decision : decisions) {
            // An import keeps the original time, except a carried-forward copy, which must not predate the text it was copied from.
            final Instant at = decision.getExternalDecidedAt() != null && decision.getCarriedFromHash() == null ? decision.getExternalDecidedAt() : decision.getCreatedAt();
            earliest.computeIfAbsent(List.of(decision.getPath(), decision.getRequirement()), key -> new HashMap<>()).merge(decision.getContentHash(), at, ContentVersions::min);
        }
        for (final ChangeRequestThread thread : threads) {
            earliest.computeIfAbsent(List.of(thread.getPath(), thread.getRequirement()), key -> new HashMap<>()).merge(thread.getContentHash(), thread.getCreatedAt(), ContentVersions::min);
        }
        // Timeline position per content: archived texts at their archive date in entry order, events after them at the same instant.
        final Map<List<String>, Map<String, Position>> timeline = new HashMap<>();
        earliest.forEach((heading, hashes) -> hashes.forEach((hash, at) ->
                timeline.computeIfAbsent(heading, key -> new HashMap<>()).merge(hash, new Position(at, Integer.MAX_VALUE), Position::min)));
        final Map<List<String>, Map<String, String>> byWords = new HashMap<>();
        currentWords.forEach((heading, words) -> byWords.computeIfAbsent(heading, key -> new HashMap<>()).put(words, current.get(heading)));
        archived.stream().sorted(Comparator.comparing(Archived::at).thenComparingInt(Archived::order)).forEach(text -> {
            final List<String> heading = List.of(text.path(), text.requirement());
            // Archived text with the same words as an earlier or the current text shares its number.
            final String hash = byWords.computeIfAbsent(heading, key -> new HashMap<>()).computeIfAbsent(text.words(), words -> text.hash());
            timeline.computeIfAbsent(heading, key -> new HashMap<>()).merge(hash, new Position(text.at(), text.order()), Position::min);
        });
        timeline.forEach((heading, hashes) -> {
            final Map<String, Integer> numbered = versions.numbers.computeIfAbsent(heading, key -> new HashMap<>());
            hashes.entrySet().stream().sorted(Map.Entry.<String, Position>comparingByValue().thenComparing(Map.Entry.comparingByKey()))
                    .forEach(entry -> numbered.put(entry.getKey(), numbered.size() + 1));
        });
        current.forEach((heading, hash) -> {
            final Map<String, Integer> numbered = versions.numbers.computeIfAbsent(heading, key -> new HashMap<>());
            numbered.putIfAbsent(hash, numbered.size() + 1);
        });
        return versions;
    }

    /** The number of this content, or 0 when it has neither events nor is current. */
    int of(final String path, final String requirement, final String hash) {
        return numbers.getOrDefault(List.of(path, requirement), Map.of()).getOrDefault(hash, 0);
    }

    /** Time of the earliest decision or thread on this content, or null when it has none. */
    Instant firstRecordedAt(final String path, final String requirement, final String hash) {
        return earliest.getOrDefault(List.of(path, requirement), Map.of()).get(hash);
    }

    /** Hashes of one requirement by number, oldest first. */
    List<String> hashes(final String path, final String requirement) {
        return numbers.getOrDefault(List.of(path, requirement), Map.of()).entrySet().stream()
                .sorted(Map.Entry.comparingByValue()).map(Map.Entry::getKey).toList();
    }

    private record Position(Instant at, int order) implements Comparable<Position> {
        @Override
        public int compareTo(final Position other) {
            return Comparator.comparing(Position::at).thenComparingInt(Position::order).compare(this, other);
        }

        static Position min(final Position a, final Position b) {
            return a.compareTo(b) <= 0 ? a : b;
        }
    }

    private static Instant min(final Instant a, final Instant b) {
        return a.isAfter(b) ? b : a;
    }
}
