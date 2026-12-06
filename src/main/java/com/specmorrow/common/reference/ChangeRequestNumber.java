package com.specmorrow.common.reference;

import java.util.OptionalInt;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The short per-project number of a change request, written {@code CR-0042} (SP-C-0018, SP-K-0020). */
public final class ChangeRequestNumber {
    // Digits only after the optional prefix, so arbitrary text never reaches a query.
    private static final Pattern WRITTEN = Pattern.compile("(?i)(?:CR-)?0*(\\d{1,9})");

    private ChangeRequestNumber() { }

    public static String format(final int number) {
        return String.format("CR-%04d", number);
    }

    /** The number in {@code text} written with or without {@code CR-} and leading zeros, in either case; empty when it is not one. */
    public static OptionalInt parse(final String text) {
        if (text == null) {
            return OptionalInt.empty();
        }
        final Matcher matcher = WRITTEN.matcher(text.strip());
        if (!matcher.matches()) {
            return OptionalInt.empty();
        }
        final int number = Integer.parseInt(matcher.group(1));
        return number < 1 ? OptionalInt.empty() : OptionalInt.of(number);
    }
}
