package com.daqem.questlines.importer.ftb;

import com.daqem.questlines.importer.ImportIdMap;
import com.daqem.questlines.importer.ImportReport;
import com.daqem.questlines.importer.ProgressImport;
import com.daqem.questlines.importer.snbt.Snbt;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Reads FTB Quests team progress ({@code <world>/ftbquests/<team>.snbt}) and translates it with the id map of an
 * earlier book import. FTB Quests keeps progress per team; every known member of a team gets the team's progress.
 * Members are the team itself (a player's personal team has the player's UUID), the players in its per-player data
 * and claimed rewards, and, when FTB Teams data is next to it, the players listed in the party file.
 */
final class FtbProgress {

    private static final UUID NIL = new UUID(0, 0);

    private final ImportIdMap ids;
    private final ImportReport report = new ImportReport("FTB Quests progress import");
    private final ProgressImport result = new ProgressImport(report);
    private final Set<String> unknown = new LinkedHashSet<>();

    private FtbProgress(ImportIdMap ids) {
        this.ids = ids;
    }

    static ProgressImport convert(Path source, ImportIdMap ids) throws IOException {
        FtbProgress progress = new FtbProgress(ids);
        List<Path> files = new ArrayList<>();
        if (Files.isRegularFile(source)) {
            files.add(source);
        } else if (Files.isDirectory(source)) {
            try (Stream<Path> list = Files.list(source)) {
                list.filter(path -> Files.isRegularFile(path) && path.getFileName().toString().endsWith(".snbt"))
                        .sorted().forEach(files::add);
            }
        } else {
            throw new IOException("No FTB Quests progress at " + source);
        }
        for (Path file : files) {
            progress.team(file);
        }
        if (!progress.unknown.isEmpty()) {
            progress.report.info("progress", "", "unknown ids", progress.unknown.size()
                    + " completed object(s) are not in the imported book (chapters, removed quests or objects that were not imported)");
        }
        progress.report.count("team files", files.size());
        progress.report.count("players", progress.result.players().size());
        return progress.result;
    }

    private void team(Path file) {
        JsonObject nbt;
        try {
            nbt = Snbt.read(file);
        } catch (IOException | RuntimeException e) {
            report.unmapped(file.getFileName().toString(), "", "team file", "Could not be read: " + e.getMessage());
            return;
        }
        String stem = file.getFileName().toString().replaceFirst("\\.snbt$", "");
        UUID team = uuid(Nbt.str(nbt, "uuid"));
        if (team == null) {
            team = uuid(stem);
        }
        if (team == null) {
            report.unmapped(file.getFileName().toString(), "", "team file", "Has no team UUID");
            return;
        }
        Set<UUID> members = members(file, nbt, team);
        TeamProgress progress = TeamProgress.of(nbt);
        for (String hex : progress.completed().keySet()) {
            if (!ids.quests.containsKey(hex) && !ids.objectives.containsKey(hex) && !ids.questlines.containsKey(hex)) {
                unknown.add(hex);
            }
        }
        int quests = apply(progress, members, "team " + team);
        report.info("team " + team, "", "members", "Applied " + quests + " quest(s) to " + members.size() + " player(s): "
                + String.join(", ", members.stream().map(UUID::toString).toList()));
    }

    /** Gives every member the team's progress on each imported quest; returns the number of quests with progress. */
    private int apply(TeamProgress progress, Set<UUID> members, String source) {
        int quests = 0;
        int partial = 0;
        for (Map.Entry<String, String> quest : ids.quests.entrySet()) {
            Identifier questId = Identifier.tryParse(quest.getValue());
            if (questId == null) {
                continue;
            }
            Long completedAt = progress.completed().get(quest.getKey());
            Map<String, Integer> counts = progress.counts(completedAt != null, ids.objectivesOf(quest.getValue()));
            if (completedAt == null && counts.isEmpty()) {
                continue;
            }
            quests++;
            List<String> rewards = ids.rewardsOf(quest.getValue());
            int times = completedAt == null ? 0 : (int) Math.max(1, progress.completions().getOrDefault(quest.getKey(), 1L));
            for (UUID member : members) {
                boolean allClaimed = completedAt != null && rewards.stream().allMatch(reward -> progress.claimed(reward, member));
                boolean anyClaimed = completedAt != null && rewards.stream().anyMatch(reward -> progress.claimed(reward, member));
                if (anyClaimed && !allClaimed) {
                    partial++;
                }
                result.player(member).put(questId, new ProgressImport.QuestRecord(counts,
                        completedAt == null ? 0 : Math.max(1, completedAt), times, allClaimed));
            }
        }
        if (partial > 0) {
            report.approximated(source, "", "claimed_rewards", partial
                    + " quest(s) had only some rewards claimed; their rewards can be claimed again");
        }
        return quests;
    }

    /**
     * The progress in one team file, by FTB hex id: task progress, completion times and counts, and the players that
     * claimed each reward (the nil UUID marks a team reward).
     */
    private record TeamProgress(Map<String, Long> taskProgress, Map<String, Long> completed, Map<String, Long> completions,
                                Map<String, Set<UUID>> claimedBy) {

        static TeamProgress of(JsonObject nbt) {
            Map<String, Set<UUID>> claimedBy = new HashMap<>();
            for (Map.Entry<String, JsonElement> entry : Nbt.compound(nbt, "claimed_rewards").entrySet()) {
                String key = entry.getKey();
                int colon = key.indexOf(':');
                UUID player = colon < 0 ? null : uuid(key.substring(0, colon));
                String reward = colon < 0 ? null : Nbt.hex(key.substring(colon + 1));
                if (player != null && reward != null) {
                    claimedBy.computeIfAbsent(reward, ignored -> new LinkedHashSet<>()).add(player);
                }
            }
            return new TeamProgress(longs(Nbt.compound(nbt, "task_progress")), longs(Nbt.compound(nbt, "completed")),
                    longs(Nbt.compound(nbt, "completion_count")), claimedBy);
        }

        /** The progress of each objective of a quest that has any, by objective id. */
        Map<String, Integer> counts(boolean questCompleted, Map<String, ImportIdMap.ObjectiveRef> objectives) {
            Map<String, Integer> counts = new LinkedHashMap<>();
            for (Map.Entry<String, ImportIdMap.ObjectiveRef> objective : objectives.entrySet()) {
                int target = Math.max(1, objective.getValue().count());
                int count;
                if (questCompleted || completed.containsKey(objective.getKey())) {
                    count = target;
                } else {
                    // Unfinished FTB tasks stay unfinished, even when their FTB goal was larger than the new one.
                    long raw = taskProgress.getOrDefault(objective.getKey(), 0L);
                    count = (int) Math.max(0, Math.min(raw, target - 1L));
                }
                if (count > 0) {
                    counts.put(objective.getValue().objective(), count);
                }
            }
            return counts;
        }

        /** Whether the player, or the whole team, claimed the reward. */
        boolean claimed(String reward, UUID player) {
            Set<UUID> by = claimedBy.getOrDefault(reward, Set.of());
            return by.contains(player) || by.contains(NIL);
        }
    }

    /** Known members of a team file. */
    private Set<UUID> members(Path file, JsonObject nbt, UUID team) {
        Set<UUID> members = new LinkedHashSet<>();
        members.add(team);
        for (String key : Nbt.compound(nbt, "player_data").keySet()) {
            UUID player = uuid(key);
            if (player != null) {
                members.add(player);
            }
        }
        for (String key : Nbt.compound(nbt, "claimed_rewards").keySet()) {
            int colon = key.indexOf(':');
            UUID player = colon < 0 ? null : uuid(key.substring(0, colon));
            if (player != null && !player.equals(NIL)) {
                members.add(player);
            }
        }
        partyMembers(file, team, members);
        return members;
    }

    /** Adds the players of the team's FTB Teams party, when the world has it: {@code <world>/ftbteams/party/<team>.snbt}. */
    private void partyMembers(Path file, UUID team, Set<UUID> members) {
        Path folder = file.toAbsolutePath().getParent();
        Path party = folder == null || folder.getParent() == null ? null
                : folder.getParent().resolve("ftbteams").resolve("party").resolve(team + ".snbt");
        if (party == null || !Files.isRegularFile(party)) {
            return;
        }
        try {
            JsonObject partyNbt = Snbt.read(party);
            for (String key : Nbt.compound(partyNbt, "ranks").keySet()) {
                UUID player = uuid(key);
                if (player != null) {
                    members.add(player);
                }
            }
        } catch (IOException | RuntimeException e) {
            report.unmapped(party.getFileName().toString(), "", "party file", "Could not be read: " + e.getMessage());
        }
    }

    private static Map<String, Long> longs(JsonObject compound) {
        Map<String, Long> result = new HashMap<>();
        for (Map.Entry<String, JsonElement> entry : compound.entrySet()) {
            String hex = Nbt.hex(entry.getKey());
            if (hex != null && entry.getValue().isJsonPrimitive() && entry.getValue().getAsJsonPrimitive().isNumber()) {
                result.put(hex, entry.getValue().getAsLong());
            }
        }
        return result;
    }

    /** A dashed or undashed UUID, or null. */
    static @Nullable UUID uuid(String text) {
        String trimmed = text.trim();
        if (trimmed.length() == 32 && trimmed.matches("[0-9a-fA-F]{32}")) {
            trimmed = trimmed.substring(0, 8) + "-" + trimmed.substring(8, 12) + "-" + trimmed.substring(12, 16) + "-"
                    + trimmed.substring(16, 20) + "-" + trimmed.substring(20);
        }
        if (trimmed.length() != 36) {
            return null;
        }
        try {
            return UUID.fromString(trimmed);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
