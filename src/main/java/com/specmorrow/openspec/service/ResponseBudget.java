package com.specmorrow.openspec.service;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * Keeps a tool response inside a character limit (design D6). Items are taken in order until the next one would
 * not fit; the rest is reported as partial with the position to continue from, never dropped silently (SP-K-0011).
 */
public final class ResponseBudget {
    /** About 25k tokens at 4 characters per token. */
    public static final int DEFAULT_LIMIT = 100_000;

    private ResponseBudget() { }

    /** {@code next} is the index to continue from, or null when nothing is left. */
    public record Slice<T>(List<T> items, boolean partial, Integer next) { }

    public static <T> Slice<T> slice(final List<T> all, final int from, final ToIntFunction<T> size) {
        return slice(all, from, size, DEFAULT_LIMIT);
    }

    // shortcut: a single item larger than the limit is still returned alone, so a read always makes progress.
    public static <T> Slice<T> slice(final List<T> all, final int from, final ToIntFunction<T> size, final int limit) {
        final List<T> taken = new ArrayList<>();
        int used = 0;
        int index = from;
        while (index < all.size()) {
            final int cost = size.applyAsInt(all.get(index));
            if (!taken.isEmpty() && used + cost > limit) {
                break;
            }
            taken.add(all.get(index));
            used += cost;
            index++;
        }
        final boolean partial = index < all.size();
        return new Slice<>(List.copyOf(taken), partial, partial ? index : null);
    }
}
