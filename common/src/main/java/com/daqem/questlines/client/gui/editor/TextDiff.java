package com.daqem.questlines.client.gui.editor;

import java.util.ArrayList;
import java.util.List;

/** A line diff (longest common subsequence) for the editor's conflict view. */
public final class TextDiff {

    public enum Kind { SAME, REMOVED, ADDED }

    public record Line(Kind kind, String text) {
    }

    /** Above this many lines on either side the diff lists every line as removed and added. */
    private static final int LIMIT = 4000;

    private TextDiff() {
    }

    public static List<Line> diff(String before, String after) {
        return diff(lines(before), lines(after));
    }

    private static List<String> lines(String text) {
        if (text.isEmpty()) {
            return List.of();
        }
        return List.of(text.split("\r?\n", -1));
    }

    public static List<Line> diff(List<String> a, List<String> b) {
        List<Line> out = new ArrayList<>();
        if (a.size() > LIMIT || b.size() > LIMIT) {
            a.forEach(line -> out.add(new Line(Kind.REMOVED, line)));
            b.forEach(line -> out.add(new Line(Kind.ADDED, line)));
            return out;
        }
        int n = a.size();
        int m = b.size();
        int[][] lcs = new int[n + 1][m + 1];
        for (int i = n - 1; i >= 0; i--) {
            for (int j = m - 1; j >= 0; j--) {
                lcs[i][j] = a.get(i).equals(b.get(j)) ? lcs[i + 1][j + 1] + 1 : Math.max(lcs[i + 1][j], lcs[i][j + 1]);
            }
        }
        int i = 0;
        int j = 0;
        while (i < n && j < m) {
            if (a.get(i).equals(b.get(j))) {
                out.add(new Line(Kind.SAME, a.get(i)));
                i++;
                j++;
            } else if (lcs[i + 1][j] >= lcs[i][j + 1]) {
                out.add(new Line(Kind.REMOVED, a.get(i++)));
            } else {
                out.add(new Line(Kind.ADDED, b.get(j++)));
            }
        }
        while (i < n) {
            out.add(new Line(Kind.REMOVED, a.get(i++)));
        }
        while (j < m) {
            out.add(new Line(Kind.ADDED, b.get(j++)));
        }
        return out;
    }
}
