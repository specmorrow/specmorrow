package com.specmorrow.openspec.service;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Finds requirement-ID mentions and resolves them against the IDs a baseline defines (SP-K-0002). */
public final class SpecReferences {
    /** A requirement ID such as {@code SE-AC-0004}. */
    public static final String ID = "[A-Z][A-Z0-9]*(?:-[A-Z0-9]+)*-\\d{3,}";

    private static final Pattern MENTION = Pattern.compile("(?<![A-Za-z0-9-])(" + ID + ")(?![A-Za-z0-9-])");

    private SpecReferences() { }

    /** Every ID mentioned in the text, in order of first mention. */
    public static Set<String> mentions(final String text) {
        final Set<String> ids = new LinkedHashSet<>();
        final Matcher matcher = MENTION.matcher(text);
        while (matcher.find()) {
            ids.add(matcher.group(1));
        }
        return ids;
    }

    /**
     * Requirement keys each requirement references: mentions in its text and scenarios that name another
     * requirement defined in the same baseline. Self-mentions and unknown IDs are dropped.
     */
    public static Map<String, Set<String>> resolve(final List<SpecRequirementParser.Requirement> baseline) {
        final Set<String> defined = new LinkedHashSet<>();
        baseline.stream().map(SpecRequirementParser.Requirement::id).filter(id -> id != null).forEach(defined::add);
        final Map<String, Set<String>> references = new java.util.LinkedHashMap<>();
        for (final SpecRequirementParser.Requirement requirement : baseline) {
            final StringBuilder text = new StringBuilder(requirement.text());
            requirement.scenarios().forEach(scenario -> text.append('\n').append(scenario.text()));
            final Set<String> targets = new LinkedHashSet<>(mentions(text.toString()));
            targets.retainAll(defined);
            targets.remove(requirement.id());
            references.put(requirement.key(), targets);
        }
        return references;
    }
}
