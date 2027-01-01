package com.daqem.questlines.importer;

import net.minecraft.resources.Identifier;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Converted player progress, not yet applied: per player, per quest. Counts are already clamped to the objective
 * targets of the imported book.
 *
 * @param players progress per player UUID
 * @param report  what could not be carried over
 */
public record ProgressImport(Map<UUID, Map<Identifier, QuestRecord>> players, ImportReport report) {

    public ProgressImport(ImportReport report) {
        this(new LinkedHashMap<>(), report);
    }

    /**
     * Progress of one quest.
     *
     * @param counts      objective id to count
     * @param completedAt completion time in epoch milliseconds, 0 when not completed
     * @param completions how often the quest was completed (repeatable quests), at least 1 when completed
     * @param claimed     whether the rewards were claimed
     */
    public record QuestRecord(Map<String, Integer> counts, long completedAt, int completions, boolean claimed) {
    }

    public Map<Identifier, QuestRecord> player(UUID player) {
        return players.computeIfAbsent(player, ignored -> new LinkedHashMap<>());
    }
}
