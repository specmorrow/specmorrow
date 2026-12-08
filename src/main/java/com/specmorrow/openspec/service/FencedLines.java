package com.specmorrow.openspec.service;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Splits Markdown into lines and marks the ones inside fenced code, so a heading in an example is
 * never read as structure. One implementation serves delta and main-spec parsing.
 */
public final class FencedLines {
    private static final Pattern FENCE = Pattern.compile("^ {0,3}(`{3,}+|~{3,}+)(.*)$");

    private FencedLines() { }

    /** {@code code} is true for a fence's opening line, its content and its closing line. */
    public record Line(String text, boolean code) { }

    public static List<Line> scan(final String content) {
        final List<Line> lines = new ArrayList<>();
        char fence = 0;
        int fenceLength = 0;
        for (final String text : content.split("\\R", -1)) {
            final Matcher delimiter = FENCE.matcher(text);
            if (fence != 0) {
                lines.add(new Line(text, true));
                if (delimiter.matches() && delimiter.group(1).charAt(0) == fence
                        && delimiter.group(1).length() >= fenceLength && delimiter.group(2).isBlank()) {
                    fence = 0;
                }
            } else if (delimiter.matches() && !(delimiter.group(1).charAt(0) == '`' && delimiter.group(2).contains("`"))) {
                fence = delimiter.group(1).charAt(0);
                fenceLength = delimiter.group(1).length();
                lines.add(new Line(text, true));
            } else {
                lines.add(new Line(text, false));
            }
        }
        return lines;
    }
}
