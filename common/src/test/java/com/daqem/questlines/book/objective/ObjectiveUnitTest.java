package com.daqem.questlines.book.objective;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

class ObjectiveUnitTest {

    private static String key(Component text) {
        return ((TranslatableContents) text.getContents()).getKey();
    }

    private static List<Object> args(Component text) {
        return Arrays.asList(((TranslatableContents) text.getContents()).getArgs());
    }

    @Test
    void countsStayPlain() {
        assertEquals("3/10", ObjectiveUnit.COUNT.progress(3, 10).getString());
    }

    @Test
    void wholeAndLargeFluidGoalsShowBuckets() {
        Component progress = ObjectiveUnit.MILLIBUCKETS.progress(1500, 4000);
        assertEquals("questlines.amount.buckets_progress", key(progress));
        assertEquals(List.of("1.5", "4"), args(progress));
        assertEquals(List.of("12.34", "12.5"), args(ObjectiveUnit.MILLIBUCKETS.progress(12345, 12500)));
        assertEquals(List.of("0", "1"), args(ObjectiveUnit.MILLIBUCKETS.progress(0, 1000)));
    }

    @Test
    void smallOrUnevenGoalsShowMillibuckets() {
        Component small = ObjectiveUnit.MILLIBUCKETS.progress(100, 250);
        assertEquals("questlines.amount.millibuckets_progress", key(small));
        assertEquals(List.of(100, 250), args(small));
        assertEquals("questlines.amount.millibuckets_progress", key(ObjectiveUnit.MILLIBUCKETS.progress(700, 1500)));
    }

    @Test
    void neverLooksDoneEarly() {
        // Rounded down: 3999 of 4000 is "3.99 / 4 B", not "4 / 4 B".
        assertEquals(List.of("3.99", "4"), args(ObjectiveUnit.MILLIBUCKETS.progress(3999, 4000)));
        // 12341 and 12345 both read "12.34"; millibuckets show it is not done yet.
        Component almost = ObjectiveUnit.MILLIBUCKETS.progress(12341, 12345);
        assertEquals("questlines.amount.millibuckets_progress", key(almost));
        assertEquals(List.of("4", "4"), args(ObjectiveUnit.MILLIBUCKETS.progress(4000, 4000)));
        assertEquals("3.99", ObjectiveUnit.buckets(3999));
    }

    @Test
    void bucketsIgnoreTheDefaultLocale() {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.GERMANY);
            assertEquals("1.5", ObjectiveUnit.buckets(1500));
            assertEquals("1234.25", ObjectiveUnit.buckets(1_234_250));
        } finally {
            Locale.setDefault(previous);
        }
    }

    @Test
    void decidesWhenBucketsReadBetter() {
        assertTrue(ObjectiveUnit.inBuckets(1000));
        assertTrue(ObjectiveUnit.inBuckets(10_500));
        assertFalse(ObjectiveUnit.inBuckets(500));
        assertFalse(ObjectiveUnit.inBuckets(2500));
    }
}
