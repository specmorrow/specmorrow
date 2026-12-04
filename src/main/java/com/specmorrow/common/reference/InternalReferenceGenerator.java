package com.specmorrow.common.reference;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * Computes the structured, checksummed {@code internalRef}: {@code <ReferenceType><yyMMdd><9-digit
 * id><3-digit check digit>}. Called by {@code InternalRefValueGenerator} just before the {@code
 * INSERT} is built (Hibernate {@code BeforeExecutionGenerator}), once the SEQUENCE-fetched id and
 * creation date are known — id and reference go out in one statement (see {@code
 * openspec/changes/internal-reference-generation}).
 *
 * <p>Two documented limits of this format, both specified rather than accidental ({@code
 * openspec/specs/internal-reference/spec.md}), recorded here because their consequences are easy to
 * miss:
 *
 * <ul>
 *   <li><b>The id ceiling.</b> Only the right-most 9 digits of the id go into the reference, so ids
 *       past 999,999,999 no longer map to distinct references. {@code internal_ref} is {@code
 *       UNIQUE}, so that surfaces as a hard insert failure, not as a silent collision — the failure
 *       mode is loud, but the ceiling has to be planned for (a longer id field, hence a longer
 *       reference) before any entity's ids approach it.
 *   <li><b>The check digit is a hash, not a checksum.</b> {@code String.hashCode} is specified by
 *       the JLS and therefore stable across JVMs and versions, which is what the spec requires of
 *       it; but it offers no guarantee of catching the single-digit and transposition errors a
 *       check digit exists for, the way a Damm or Verhoeff digit would. Changing the algorithm is a
 *       breaking change, not a refactor: {@code InternalReferenceFormat.isWellFormed} recomputes
 *       it, so every already-issued reference would become malformed — and malformed is
 *       indistinguishable from unknown by design, so lookups would 404 rather than fail loudly. It
 *       needs dual validation (accept both algorithms) before minting under a new one.
 * </ul>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class InternalReferenceGenerator {
    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("yyMMdd").withZone(ZoneOffset.UTC);
    private static final int ID_DIGITS = 9;
    private static final int CHECK_DIGIT_MODULUS = 999;

    public static String generate(
            final ReferenceType referenceType, final Instant createdAt, final long id) {
        final String prefix =
                String.format(
                        "%02d%s%s",
                        referenceType.getCode(),
                        DATE_FORMAT.format(createdAt),
                        rightmostDigits(id));
        return prefix + checkDigit(prefix);
    }

    private static String rightmostDigits(final long id) {
        final String full = String.format("%0" + ID_DIGITS + "d", id);
        return full.substring(Math.max(0, full.length() - ID_DIGITS));
    }

    private static String checkDigit(final String prefix) {
        return String.format("%03d", Math.floorMod(prefix.hashCode(), CHECK_DIGIT_MODULUS));
    }
}
