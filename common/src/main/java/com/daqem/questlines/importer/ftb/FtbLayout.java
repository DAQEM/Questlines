package com.daqem.questlines.importer.ftb;

import com.daqem.questlines.importer.ImportReport;
import com.google.gson.JsonPrimitive;

/** How FTB quest nodes are laid out in Questlines terms: node shapes, and positions and sizes as tidy numbers. */
final class FtbLayout {

    private FtbLayout() {
    }

    /** The Questlines shape of an FTB shape; shapes without a counterpart are approximated and reported. */
    static String shape(String ftbShape, ImportReport report, String source, String target) {
        return switch (ftbShape) {
            case "", "default", "circle" -> "circle";
            case "square", "rsquare" -> "square";
            case "diamond" -> "diamond";
            case "hexagon" -> "hexagon";
            case "octagon", "pentagon", "gear" -> {
                report.approximated(source, target, "shape", "Shape " + ftbShape + " became hexagon");
                yield "hexagon";
            }
            default -> {
                report.approximated(source, target, "shape", "Shape " + ftbShape + " became circle");
                yield "circle";
            }
        };
    }

    /** Whole numbers as integers, others rounded to 3 decimals, so files stay tidy. */
    static JsonPrimitive number(double value) {
        double rounded = Math.round(value * 1000.0) / 1000.0;
        if (rounded == Math.rint(rounded) && Math.abs(rounded) < 1e9) {
            return new JsonPrimitive((long) rounded);
        }
        return new JsonPrimitive(rounded);
    }
}
