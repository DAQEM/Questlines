package com.daqem.questlines.book.objective;

import net.minecraft.network.chat.Component;

import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/**
 * What an objective's count measures, so the quest book, HUD and Quest Display show progress readably.
 */
public enum ObjectiveUnit {
    /** Items, kills, levels and everything else: {@code 3/10}. */
    COUNT,
    /**
     * Fluid in millibuckets: {@code 1.5 / 4 B} when the goal is whole buckets or at least {@value #LARGE_BUCKETS}
     * buckets, {@code 250 / 500 mB} otherwise.
     */
    MILLIBUCKETS;

    public static final int BUCKET = 1000;
    /** From this many buckets on, fluid goals are shown in buckets even when they are not whole buckets. */
    public static final int LARGE_BUCKETS = 10;

    /** The progress text for {@code current} of {@code required}. */
    public Component progress(int current, int required) {
        if (this == COUNT) {
            return Component.literal(current + "/" + required);
        }
        if (inBuckets(required)) {
            String done = buckets(current);
            String goal = buckets(required);
            // Never show "4 / 4 B" for 3999 mB: fall back to millibuckets when the rounded numbers meet too early.
            if (current >= required || !done.equals(goal)) {
                return Component.translatable("questlines.amount.buckets_progress", done, goal);
            }
        }
        return Component.translatable("questlines.amount.millibuckets_progress", current, required);
    }

    /** Whether a fluid goal of {@code required} millibuckets reads better in buckets. */
    public static boolean inBuckets(int required) {
        return required >= BUCKET && (required % BUCKET == 0 || required >= LARGE_BUCKETS * BUCKET);
    }

    /**
     * Millibuckets as buckets with at most two decimals, rounded down so a goal never looks reached early:
     * {@code 1500} is {@code "1.5"}, {@code 4000} is {@code "4"}. Uses a dot whatever the JVM locale, like vanilla's
     * attribute tooltips.
     */
    public static String buckets(int millibuckets) {
        DecimalFormat format = new DecimalFormat("#.##", DecimalFormatSymbols.getInstance(Locale.ROOT));
        format.setRoundingMode(RoundingMode.DOWN);
        return format.format(millibuckets / (double) BUCKET);
    }
}
