package com.specmorrow.common.reference;

import java.util.regex.Pattern;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * Recognizes whether a caller-supplied {@code internalRef} matches the structured layout from
 * {@link InternalReferenceGenerator}. A malformed reference MUST be treated identically to an
 * unknown-but-well-formed reference (internal-reference spec: "Lookup by internal reference").
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class InternalReferenceFormat {
    /**
     * ReferenceType(2) + yyMMdd(6) + id(9) + check(3) = 22 digits with no DomainType prefix; a
     * DomainType prefix only lengthens it. Capped at 35 per the internal-reference spec (well below
     * the VARCHAR(64) column bound).
     */
    private static final int MIN_LENGTH = 20;

    private static final int MAX_LENGTH = 33;
    private static final Pattern STRUCTURED_PATTERN = Pattern.compile("\\d+");

    public static boolean isWellFormed(final String internalRef) {
        if (internalRef == null
                || internalRef.length() < MIN_LENGTH
                || internalRef.length() > MAX_LENGTH
                || !STRUCTURED_PATTERN.matcher(internalRef).matches()) {
            return false;
        }
        final String prefix = internalRef.substring(0, internalRef.length() - 3);
        final String checkDigit = internalRef.substring(internalRef.length() - 3);
        return checkDigit.equals(String.format("%03d", Math.floorMod(prefix.hashCode(), 999)));
    }
}
