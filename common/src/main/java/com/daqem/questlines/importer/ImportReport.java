package com.daqem.questlines.importer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What an import could not carry over. Every entry names the object in the source format (for FTB Quests its hex id),
 * where it ended up, and why. Rendered as a Markdown file next to the imported book, and summarised in chat.
 */
public final class ImportReport {

    /** How much was lost. */
    public enum Severity {
        /** Dropped: the book has nothing in its place. */
        UNMAPPED("Not imported"),
        /** Imported with a different behaviour or a placeholder. */
        APPROXIMATED("Approximated"),
        /** Worth knowing, nothing was lost. */
        INFO("Notes");

        private final String heading;

        Severity(String heading) {
            this.heading = heading;
        }

        public String heading() {
            return heading;
        }
    }

    /**
     * One finding.
     *
     * @param sourceId the object in the source format, for example {@code quest 1A2B3C4D5E6F7A8B}
     * @param target   the Questlines id it became, or empty
     * @param what     the property or object that was affected, for example {@code task fluid}
     * @param reason   why it could not be imported as is
     */
    public record Entry(Severity severity, String sourceId, String target, String what, String reason) {
    }

    private final String title;
    private final List<Entry> entries = new ArrayList<>();
    private final Map<String, Integer> counts = new LinkedHashMap<>();
    private final List<String> notes = new ArrayList<>();

    public ImportReport(String title) {
        this.title = title;
    }

    public void add(Severity severity, String sourceId, String target, String what, String reason) {
        entries.add(new Entry(severity, sourceId, target == null ? "" : target, what, reason));
    }

    public void unmapped(String sourceId, String target, String what, String reason) {
        add(Severity.UNMAPPED, sourceId, target, what, reason);
    }

    public void approximated(String sourceId, String target, String what, String reason) {
        add(Severity.APPROXIMATED, sourceId, target, what, reason);
    }

    public void info(String sourceId, String target, String what, String reason) {
        add(Severity.INFO, sourceId, target, what, reason);
    }

    /** Adds to a named counter, such as {@code quests}, shown in the summary in insertion order. */
    public void count(String name, int amount) {
        counts.merge(name, amount, Integer::sum);
    }

    public int count(String name) {
        return counts.getOrDefault(name, 0);
    }

    /** A free-form line for the report header, such as the source path. */
    public void note(String line) {
        notes.add(line);
    }

    public List<Entry> entries() {
        return Collections.unmodifiableList(entries);
    }

    public Map<String, Integer> counts() {
        return Collections.unmodifiableMap(counts);
    }

    public long count(Severity severity) {
        return entries.stream().filter(entry -> entry.severity() == severity).count();
    }

    /** {@code 12 questlines, 140 quests, ...}, for chat. */
    public String countsLine() {
        List<String> parts = new ArrayList<>();
        counts.forEach((name, value) -> parts.add(value + " " + name));
        return String.join(", ", parts);
    }

    /** The report as Markdown: header, counts, then one table per severity. */
    public String render() {
        StringBuilder out = new StringBuilder();
        out.append("# ").append(title).append("\n\n");
        for (String note : notes) {
            out.append("- ").append(note).append('\n');
        }
        if (!notes.isEmpty()) {
            out.append('\n');
        }
        if (!counts.isEmpty()) {
            out.append("Imported: ").append(countsLine()).append(".\n\n");
        }
        Map<Severity, List<Entry>> bySeverity = new EnumMap<>(Severity.class);
        for (Entry entry : entries) {
            bySeverity.computeIfAbsent(entry.severity(), ignored -> new ArrayList<>()).add(entry);
        }
        if (bySeverity.isEmpty()) {
            out.append("Everything was imported.\n");
            return out.toString();
        }
        for (Severity severity : Severity.values()) {
            List<Entry> list = bySeverity.get(severity);
            if (list == null) {
                continue;
            }
            out.append("## ").append(severity.heading()).append(" (").append(list.size()).append(")\n\n");
            out.append("| Source | Imported as | What | Reason |\n|---|---|---|---|\n");
            for (Entry entry : list) {
                out.append("| ").append(cell(entry.sourceId()))
                        .append(" | ").append(cell(entry.target()))
                        .append(" | ").append(cell(entry.what()))
                        .append(" | ").append(cell(entry.reason())).append(" |\n");
            }
            out.append('\n');
        }
        return out.toString();
    }

    private static String cell(String text) {
        return text.replace("|", "\\|").replace("\r", "").replace("\n", " ");
    }
}
