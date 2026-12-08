package com.specmorrow.openspec.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Parses a change's delta spec into operations on requirements, ignoring fenced examples (design D3, D7). */
public final class DeltaParser {
    private static final Pattern HEADING = Pattern.compile("^ {0,3}(#{1,6})(?:\\s++|$)(.*)$");
    private static final Pattern SECTION = Pattern.compile("^(ADDED|MODIFIED|REMOVED|RENAMED)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern REQUIREMENT = Pattern.compile("^Requirement:\\s*+(.+)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern RENAME_FROM = Pattern.compile("^\\s*+[-*]\\s*+FROM:\\s*+`?###\\s*+Requirement:\\s*+(.+)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern RENAME_TO = Pattern.compile("^\\s*+[-*]\\s*+TO:\\s*+`?###\\s*+Requirement:\\s*+(.+)$", Pattern.CASE_INSENSITIVE);

    private DeltaParser() { }

    public enum Type { ADDED, MODIFIED, REMOVED, RENAMED }

    /**
     * {@code key} and {@code id} describe the requirement acted on (the old one for a rename); {@code newKey} is
     * set only for a rename. {@code text} is the whole requirement section, empty for REMOVED and RENAMED entries
     * that carry none.
     */
    public record Operation(String capability, Type type, String key, String id, String title,
            String newKey, String newId, String newTitle, String text) { }

    /** The capability a spec path belongs to, e.g. {@code mem/policy} for {@code specs/mem/policy/spec.md}. */
    public static String capability(final String path) {
        final String suffix = "/spec.md";
        if (!path.endsWith(suffix)) {
            return path;
        }
        final String head = path.substring(0, path.length() - suffix.length());
        final int start = head.startsWith("specs/") ? "specs/".length() : head.indexOf("/specs/") < 0 ? -1 : head.indexOf("/specs/") + "/specs/".length();
        final String capability = start < 0 ? "" : head.substring(start);
        return capability.isEmpty() || capability.endsWith("/") || capability.contains("//") ? path : capability;
    }

    /** Drops a closing backtick that wraps a renamed heading. */
    private static String unwrap(final String text) {
        return text.endsWith("`") ? text.substring(0, text.length() - 1) : text;
    }

    public static List<Operation> parse(final String path, final String content) {
        final String capability = capability(path);
        final List<Operation> operations = new ArrayList<>();
        Type section = null;
        List<String> block = null;
        String blockHeading = null;
        String renameFrom = null;
        for (final FencedLines.Line line : FencedLines.scan(content)) {
            final Matcher heading = line.code() ? null : HEADING.matcher(line.text().stripTrailing());
            final boolean isHeading = heading != null && heading.matches();
            if (isHeading && heading.group(1).length() <= 3) {
                flush(operations, capability, section, blockHeading, block);
                block = null;
                blockHeading = null;
                if (heading.group(1).length() == 2) {
                    final Matcher sectionMatch = SECTION.matcher(heading.group(2));
                    section = sectionMatch.lookingAt() ? Type.valueOf(sectionMatch.group(1).toUpperCase(Locale.ROOT)) : null;
                    renameFrom = null;
                } else if (section != null && section != Type.RENAMED) {
                    final Matcher requirement = REQUIREMENT.matcher(heading.group(2));
                    if (requirement.matches()) {
                        blockHeading = requirement.group(1);
                        block = new ArrayList<>();
                    }
                }
            } else if (section == Type.RENAMED && !line.code()) {
                final Matcher from = RENAME_FROM.matcher(line.text().stripTrailing());
                final Matcher to = RENAME_TO.matcher(line.text().stripTrailing());
                if (from.matches()) {
                    renameFrom = unwrap(from.group(1));
                } else if (to.matches() && renameFrom != null) {
                    final SpecRequirementParser.Heading old = SpecRequirementParser.heading(capability, renameFrom);
                    final SpecRequirementParser.Heading renamed = SpecRequirementParser.heading(capability, unwrap(to.group(1)));
                    operations.add(new Operation(capability, Type.RENAMED, old.key(), old.id(), old.title(),
                            renamed.key(), renamed.id(), renamed.title(), ""));
                    renameFrom = null;
                }
            }
            if (block != null) {
                block.add(line.text());
            }
        }
        flush(operations, capability, section, blockHeading, block);
        return List.copyOf(operations);
    }

    private static void flush(final List<Operation> operations, final String capability, final Type section,
            final String heading, final List<String> block) {
        if (block == null || heading == null) {
            return;
        }
        final SpecRequirementParser.Heading parsed = SpecRequirementParser.heading(capability, heading);
        operations.add(new Operation(capability, section, parsed.key(), parsed.id(), parsed.title(),
                null, null, null, String.join("\n", block).stripTrailing()));
    }
}
