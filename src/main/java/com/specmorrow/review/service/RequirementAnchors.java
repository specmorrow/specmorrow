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

public final class RequirementAnchors {
    private static final Pattern FENCE = Pattern.compile("^ {0,3}(`{3,}|~{3,})(.*)$");
    private static final Pattern SECTION = Pattern.compile("^ {0,3}##\\s+(ADDED|MODIFIED|REMOVED|RENAMED)\\b.*", Pattern.CASE_INSENSITIVE);
    private static final Pattern REQUIREMENT = Pattern.compile("^ {0,3}###\\s+Requirement:\\s*(.+?)\\s*$", Pattern.CASE_INSENSITIVE);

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
        char fence = 0;
        int fenceLength = 0;
        String heading = null;
        final List<String> section = new ArrayList<>();
        for (final String line : file.getContent().split("\\R", -1)) {
            final Matcher delimiter = FENCE.matcher(line);
            if (fence != 0) {
                if (heading != null) {
                    section.add(line);
                }
                if (delimiter.matches() && delimiter.group(1).charAt(0) == fence
                        && delimiter.group(1).length() >= fenceLength && delimiter.group(2).isBlank()) {
                    fence = 0;
                }
                continue;
            }
            if (delimiter.matches() && !(delimiter.group(1).charAt(0) == '`' && delimiter.group(2).contains("`"))) {
                fence = delimiter.group(1).charAt(0);
                fenceLength = delimiter.group(1).length();
            } else if (line.matches("^ {0,3}##\\s+.*")) {
                save(anchors, file.getPath(), heading, section, sectionName);
                heading = null;
                section.clear();
                final Matcher sectionHeader = SECTION.matcher(line);
                operation = baseline || sectionHeader.matches();
                sectionName = !baseline && sectionHeader.matches() ? sectionHeader.group(1).toUpperCase(Locale.ROOT) : null;
            } else if (line.matches("^ {0,3}###\\s+.*")) {
                save(anchors, file.getPath(), heading, section, sectionName);
                section.clear();
                final Matcher requirement = REQUIREMENT.matcher(line);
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
