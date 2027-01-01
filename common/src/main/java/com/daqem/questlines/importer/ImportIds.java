package com.daqem.questlines.importer;

import java.text.Normalizer;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Readable ids for imported objects. {@link #slug} turns a title into a safe path segment ({@code a-z}, {@code 0-9}
 * and {@code _}); {@link #allocate} makes it unique within a scope (a questline folder, the objectives of a quest...)
 * by adding {@code _2}, {@code _3} and so on. Allocation is deterministic, so importing the same book twice gives the
 * same ids, and {@link #reserve} keeps ids from an earlier import stable even when titles change.
 */
public final class ImportIds {

    /** Longest generated segment, so file names stay readable. */
    public static final int MAX_LENGTH = 40;
    /** Names that have a meaning of their own at the top of a book namespace. */
    public static final Set<String> RESERVED_FOLDERS = Set.of("lang", "reward_tables", "presets", "book", "main");

    private final Map<String, Set<String>> used = new HashMap<>();

    /**
     * A path segment for {@code text}: accents removed, lowercase, runs of other characters turned into one
     * {@code _}, trimmed to {@link #MAX_LENGTH} at a word boundary when possible. Empty input gives {@code fallback}.
     */
    public static String slug(String text, String fallback) {
        String normalized = Normalizer.normalize(text == null ? "" : text, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT);
        StringBuilder out = new StringBuilder();
        boolean pendingSeparator = false;
        for (int i = 0; i < normalized.length(); i++) {
            char c = normalized.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')) {
                if (pendingSeparator && !out.isEmpty()) {
                    out.append('_');
                }
                pendingSeparator = false;
                out.append(c);
            } else if (c != '\'' && c != '’') {
                // Apostrophes join words: "Steve's" becomes "steves".
                pendingSeparator = true;
            }
        }
        String slug = out.toString();
        if (slug.length() > MAX_LENGTH) {
            int cut = slug.lastIndexOf('_', MAX_LENGTH);
            slug = cut >= MAX_LENGTH / 2 ? slug.substring(0, cut) : slug.substring(0, MAX_LENGTH);
        }
        return slug.isEmpty() ? fallback : slug;
    }

    /** Marks {@code name} as taken in {@code scope}; returns false when it already was. */
    public boolean reserve(String scope, String name) {
        return used.computeIfAbsent(scope, ignored -> new HashSet<>()).add(name);
    }

    public boolean taken(String scope, String name) {
        return used.getOrDefault(scope, Set.of()).contains(name);
    }

    /** {@code base}, or {@code base_2}, {@code base_3}... whichever is free first in {@code scope}; reserves it. */
    public String allocate(String scope, String base) {
        Set<String> names = used.computeIfAbsent(scope, ignored -> new HashSet<>());
        if (names.add(base)) {
            return base;
        }
        for (int i = 2; ; i++) {
            String candidate = base + "_" + i;
            if (names.add(candidate)) {
                return candidate;
            }
        }
    }
}
