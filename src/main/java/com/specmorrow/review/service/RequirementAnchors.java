package com.specmorrow.review.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.specmorrow.common.fingerprint.ContentFingerprint;
import com.specmorrow.dto.OpenSpecSnapshotFileDto;
import com.specmorrow.openspec.service.FencedLines;

public final class RequirementAnchors {
    private static final Pattern SECTION = Pattern.compile("^ {0,3}##\\s++(ADDED|MODIFIED|REMOVED|RENAMED)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern REQUIREMENT = Pattern.compile("^ {0,3}###\\s++Requirement:\\s*+(.+)$", Pattern.CASE_INSENSITIVE);

    private static final Pattern H2 = Pattern.compile("^ {0,3}##\\s");
    private static final Pattern H3 = Pattern.compile("^ {0,3}###\\s");

    private RequirementAnchors() { }

    /** {@code operation} is the delta section (ADDED, MODIFIED, REMOVED) or null in a baseline spec. */
    public record Anchor(String path, String requirement, String contentHash, String content, String operation) { }

    /** Text with whitespace collapsed, to compare contents that differ only in line wrapping. */
    public static String words(final String text) {
        return String.join(" ", text.strip().split("\\s+"));
    }

    /** Requirements of a change's delta sections. */
    public static List<Anchor> parse(final OpenSpecSnapshotFileDto file) {
        return parse(file, false);
    }

    /** Every requirement of a baseline spec, whatever its section (SP-RV-0024). */
    public static List<Anchor> parseBaseline(final OpenSpecSnapshotFileDto file) {
        return parse(file, true);
    }

    private static List<Anchor> parse(final OpenSpecSnapshotFileDto file, final boolean baseline) {
        final Map<String, Anchor> anchors = new LinkedHashMap<>();
        boolean operation = baseline;
        String sectionName = null;
        String heading = null;
        final List<String> section = new ArrayList<>();
        for (final FencedLines.Line scanned : FencedLines.scan(file.getContent())) {
            final String line = scanned.text();
            if (scanned.code()) {
                if (heading != null) {
                    section.add(line);
                }
                continue;
            }
            if (H2.matcher(line).lookingAt()) {
                save(anchors, file.getPath(), heading, section, sectionName);
                heading = null;
                section.clear();
                final Matcher sectionHeader = SECTION.matcher(line);
                operation = baseline || sectionHeader.lookingAt();
                sectionName = !baseline && sectionHeader.lookingAt() ? sectionHeader.group(1).toUpperCase(Locale.ROOT) : null;
            } else if (H3.matcher(line).lookingAt()) {
                save(anchors, file.getPath(), heading, section, sectionName);
                section.clear();
                final Matcher requirement = REQUIREMENT.matcher(line.stripTrailing());
                heading = operation && requirement.matches() ? requirement.group(1) : null;
            }
            if (heading != null) {
                section.add(line);
            }
        }
        save(anchors, file.getPath(), heading, section, sectionName);
        return List.copyOf(anchors.values());
    }

    private static void save(final Map<String, Anchor> anchors, final String path,
            final String heading, final List<String> section, final String operation) {
        if (heading != null) {
            final String content = String.join("\n", section).stripTrailing();
            anchors.put(heading, new Anchor(path, heading, ContentFingerprint.sha256Hex(content), content, operation));
        }
    }
}
