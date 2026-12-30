package com.daqem.questlines.importer.ftb;

import com.daqem.questlines.importer.ImportReport;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FtbLayoutTest {

    @Test
    void shapesWithACounterpartAreKeptQuietly() {
        ImportReport report = new ImportReport("test");
        assertEquals("circle", FtbLayout.shape("", report, "s", "t"));
        assertEquals("circle", FtbLayout.shape("default", report, "s", "t"));
        assertEquals("circle", FtbLayout.shape("circle", report, "s", "t"));
        assertEquals("square", FtbLayout.shape("square", report, "s", "t"));
        assertEquals("square", FtbLayout.shape("rsquare", report, "s", "t"));
        assertEquals("diamond", FtbLayout.shape("diamond", report, "s", "t"));
        assertEquals("hexagon", FtbLayout.shape("hexagon", report, "s", "t"));
        assertTrue(report.entries().isEmpty());
    }

    @Test
    void otherShapesAreApproximatedAndReported() {
        ImportReport report = new ImportReport("test");
        assertEquals("hexagon", FtbLayout.shape("octagon", report, "quest 1", "pack:a/b"));
        assertEquals("hexagon", FtbLayout.shape("gear", report, "quest 2", "pack:a/c"));
        assertEquals("circle", FtbLayout.shape("heart", report, "quest 3", "pack:a/d"));
        assertEquals(3, report.count(ImportReport.Severity.APPROXIMATED));
        ImportReport.Entry heart = report.entries().get(2);
        assertEquals("quest 3", heart.sourceId());
        assertEquals("pack:a/d", heart.target());
        assertEquals("shape", heart.what());
        assertEquals("Shape heart became circle", heart.reason());
        assertEquals("Shape octagon became hexagon", report.entries().getFirst().reason());
    }

    @Test
    void numbersAreIntegersWhenWholeAndRoundedOtherwise() {
        assertEquals("3", FtbLayout.number(3.0).toString());
        assertEquals("-2", FtbLayout.number(-2.0).toString());
        assertEquals("1.5", FtbLayout.number(1.5).toString());
        assertEquals("0.333", FtbLayout.number(1.0 / 3).toString());
        assertEquals("1", FtbLayout.number(1.0004).toString(), "rounding can make a whole number");
        assertTrue(FtbLayout.number(3.0).getAsNumber() instanceof Long);
        assertEquals(2.0E9, FtbLayout.number(2.0E9).getAsDouble(), "huge values stay doubles");
        assertFalse(FtbLayout.number(2.0E9).getAsNumber() instanceof Long);
    }
}
