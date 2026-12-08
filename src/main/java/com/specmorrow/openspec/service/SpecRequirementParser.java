package com.specmorrow.openspec.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.specmorrow.common.fingerprint.ContentFingerprint;

/** Parses a main spec into its requirements, scenarios, purpose and sidebar label (design D3). */
public final class SpecRequirementParser {
    private static final Pattern HEADING = Pattern.compile("^ {0,3}(#{1,6})(?:\\s++|$)(.*)$");
    private static final Pattern REQUIREMENT = Pattern.compile("^Requirement:\\s*+(.+)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern SCENARIO = Pattern.compile("^Scenario:\\s*+(.*)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern LEADING_ID = Pattern.compile("^`(" + SpecReferences.ID + ")`\\s*(.*)$");
    private static final Pattern SIDEBAR_LABEL = Pattern.compile("^sidebar_label:\\s*+(.+)$");

    private SpecRequirementParser() { }

    public record Scenario(String name, String text) { }

    /** {@code id} is null without a leading code-formatted ID; {@code key} is the ID, else path and normalised title. */
    public record Requirement(String key, String id, String title, String text, List<Scenario> scenarios,
            int ordinal, String contentHash) { }

    public record Spec(String path, String sidebarLabel, String purpose, List<Requirement> requirements) { }

    public static Spec parse(final String path, final String content) {
        final List<FencedLines.Line> lines = FencedLines.scan(content);
        final int bodyStart = frontmatterEnd(lines);
        final String sidebarLabel = sidebarLabel(lines, bodyStart);
        final List<Requirement> requirements = new ArrayList<>();
        String purpose = null;
        boolean inPurpose = false;
        List<String> block = null;
        for (int i = bodyStart; i <= lines.size(); i++) {
            final FencedLines.Line line = i < lines.size() ? lines.get(i) : null;
            final Matcher heading = line != null && !line.code() ? HEADING.matcher(line.text().stripTrailing()) : null;
            final boolean isHeading = heading != null && heading.matches();
            if (line == null || (isHeading && heading.group(1).length() <= 3)) {
                if (block != null) {
                    requirements.add(requirement(path, block, requirements.size() + 1));
                    block = null;
                }
                if (line == null) {
                    break;
                }
                inPurpose = heading.group(1).length() == 2 && heading.group(2).equalsIgnoreCase("Purpose");
                if (heading.group(1).length() == 3 && REQUIREMENT.matcher(heading.group(2)).matches()) {
                    block = new ArrayList<>();
                }
            } else if (inPurpose && purpose == null && !line.text().isBlank() && !isHeading) {
                purpose = firstParagraph(lines, i);
            }
            if (block != null) {
                block.add(line.text());
            }
        }
        return new Spec(path, sidebarLabel, purpose, List.copyOf(requirements));
    }

    /** A requirement heading's text without the {@code Requirement:} prefix. */
    public record Heading(String id, String title, String key) { }

    /** Key is the ID when present, else capability and normalised title, as OpenSpec matches MODIFIED headers. */
    public static Heading heading(final String capability, final String headingText) {
        final String text = headingText.strip();
        final Matcher withId = LEADING_ID.matcher(text);
        final String id = withId.matches() ? withId.group(1) : null;
        final String title = withId.matches() ? withId.group(2).strip() : text;
        final String key = id != null ? id : capability + "#" + title.replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
        return new Heading(id, title, key);
    }

    private static Requirement requirement(final String path, final List<String> block, final int ordinal) {
        final Matcher heading = HEADING.matcher(block.getFirst().stripTrailing());
        heading.matches();
        final String headingText = REQUIREMENT.matcher(heading.group(2)).replaceFirst("$1").strip();
        final Heading parsed = heading(DeltaParser.capability(path), headingText);
        final String id = parsed.id();
        final String title = parsed.title();
        final String key = parsed.key();

        final List<String> text = new ArrayList<>();
        final List<Scenario> scenarios = new ArrayList<>();
        String scenarioName = null;
        final List<String> scenarioText = new ArrayList<>();
        boolean fenced = false;
        for (final String line : block.subList(1, block.size())) {
            final Matcher h = fenced ? null : HEADING.matcher(line.stripTrailing());
            if (h != null && h.matches() && h.group(1).length() == 4) {
                if (scenarioName != null) {
                    scenarios.add(new Scenario(scenarioName, String.join("\n", scenarioText).strip()));
                }
                final Matcher scenario = SCENARIO.matcher(h.group(2));
                scenarioName = scenario.matches() ? scenario.group(1).strip() : h.group(2);
                scenarioText.clear();
                continue;
            }
            if (line.stripLeading().startsWith("```") || line.stripLeading().startsWith("~~~")) {
                fenced = !fenced;
            }
            (scenarioName == null ? text : scenarioText).add(line);
        }
        if (scenarioName != null) {
            scenarios.add(new Scenario(scenarioName, String.join("\n", scenarioText).strip()));
        }
        final String hash = ContentFingerprint.sha256Hex(String.join("\n", block).stripTrailing());
        return new Requirement(key, id, title, String.join("\n", text).strip(), List.copyOf(scenarios), ordinal, hash);
    }

    private static String firstParagraph(final List<FencedLines.Line> lines, final int start) {
        final List<String> paragraph = new ArrayList<>();
        for (int i = start; i < lines.size() && !lines.get(i).text().isBlank(); i++) {
            paragraph.add(lines.get(i).text().strip());
        }
        return String.join(" ", paragraph);
    }

    private static int frontmatterEnd(final List<FencedLines.Line> lines) {
        if (lines.isEmpty() || !lines.getFirst().text().strip().equals("---")) {
            return 0;
        }
        for (int i = 1; i < lines.size(); i++) {
            if (lines.get(i).text().strip().equals("---")) {
                return i + 1;
            }
        }
        return 0;
    }

    private static String unquote(final String value) {
        final int start = value.startsWith("\"") || value.startsWith("'") ? 1 : 0;
        final int end = value.length() > start && (value.endsWith("\"") || value.endsWith("'")) ? value.length() - 1 : value.length();
        return value.substring(start, end);
    }

    private static String sidebarLabel(final List<FencedLines.Line> lines, final int bodyStart) {
        for (int i = 1; i < bodyStart - 1; i++) {
            final Matcher label = SIDEBAR_LABEL.matcher(lines.get(i).text().stripTrailing());
            if (label.matches()) {
                return unquote(label.group(1));
            }
        }
        return null;
    }
}
