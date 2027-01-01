package com.daqem.questlines.client.data;

import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.progress.QuestState;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Which quests the player has already looked at in the book, per server and player, so the book can mark newly
 * unlocked and newly claimable quests with a dot until they are seen. Kept on the client only: it is a display
 * concern, needs no protocol or save data changes, and a lost file only brings back a few dots.
 *
 * <p>A quest is "new" when it is in a notable stage ({@link Stage}) the player has not seen it in yet. Quests that
 * were on screen while the book was open are committed as seen when the book closes, so their dots stay visible for
 * that visit; hovering or selecting a quest commits it right away.
 */
public final class SeenQuests {

    private static final Logger LOGGER = LoggerFactory.getLogger("Questlines");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** The stages worth a dot. */
    public enum Stage {
        /** Available or active: the quest can be worked on. */
        UNLOCKED,
        /** Completed with rewards waiting to be claimed by hand. */
        CLAIMABLE;

        static @Nullable Stage of(QuestView quest, QuestState state) {
            return switch (state) {
                case AVAILABLE, ACTIVE -> UNLOCKED;
                case COMPLETED -> quest.autoClaim() ? null : CLAIMABLE;
                default -> null;
            };
        }
    }

    private final Map<Identifier, Stage> seen = new HashMap<>();
    /** Quests shown during the current book visit, committed when the book closes. */
    private final Map<Identifier, Stage> pending = new HashMap<>();
    private @Nullable Path file;
    private boolean dirty;

    /** The stage that makes {@code quest} new right now, or null when it is not new. */
    public @Nullable Stage newStage(QuestView quest, QuestState state) {
        Stage stage = Stage.of(quest, state);
        return stage != null && seen.get(quest.id()) != stage ? stage : null;
    }

    public boolean isNew(QuestView quest, QuestState state) {
        return newStage(quest, state) != null;
    }

    /** Like {@link #isNew} but also counts quests already shown during this visit as seen; used for the sidebar. */
    public boolean isUnviewed(QuestView quest, QuestState state) {
        Stage stage = newStage(quest, state);
        return stage != null && pending.get(quest.id()) != stage;
    }

    /** Remembers that {@code quest} was shown; it stays new until {@link #commit()}. */
    public void viewed(QuestView quest, QuestState state) {
        Stage stage = Stage.of(quest, state);
        if (stage != null && seen.get(quest.id()) != stage) {
            pending.put(quest.id(), stage);
        }
    }

    /** Marks {@code quest} as seen right away (hovered or opened). */
    public void markSeen(QuestView quest, QuestState state) {
        Stage stage = Stage.of(quest, state);
        if (stage != null && seen.put(quest.id(), stage) != stage) {
            dirty = true;
        }
        pending.remove(quest.id());
    }

    /** Moves everything shown during this visit into the seen set. */
    public void commit() {
        for (Map.Entry<Identifier, Stage> entry : pending.entrySet()) {
            if (seen.put(entry.getKey(), entry.getValue()) != entry.getValue()) {
                dirty = true;
            }
        }
        pending.clear();
    }

    /**
     * Forgets quests that left their seen stage (claimed, locked again, reset), so a repeatable quest that becomes
     * available again gets a new dot.
     */
    public void prune(Function<Identifier, @Nullable QuestView> quests, Function<Identifier, QuestState> states) {
        Set<Identifier> stale = new HashSet<>();
        for (Map.Entry<Identifier, Stage> entry : seen.entrySet()) {
            QuestView quest = quests.apply(entry.getKey());
            if (quest == null) {
                continue; // Keep entries of quests a reload may bring back.
            }
            if (Stage.of(quest, states.apply(entry.getKey())) != entry.getValue()) {
                stale.add(entry.getKey());
            }
        }
        if (!stale.isEmpty()) {
            seen.keySet().removeAll(stale);
            dirty = true;
        }
    }

    public void clear() {
        seen.clear();
        pending.clear();
        file = null;
        dirty = false;
    }

    @Nullable Path file() {
        return file;
    }

    /** Switches to the file of another server or player, loading what was saved there. */
    public void load(Path file) {
        clear();
        this.file = file;
        if (!Files.isRegularFile(file)) {
            return;
        }
        try {
            JsonElement root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
            JsonObject quests = root.getAsJsonObject().getAsJsonObject("quests");
            if (quests == null) {
                return;
            }
            for (Map.Entry<String, JsonElement> entry : quests.entrySet()) {
                Identifier id = Identifier.tryParse(entry.getKey());
                Stage stage = parseStage(entry.getValue().getAsString());
                if (id != null && stage != null) {
                    seen.put(id, stage);
                }
            }
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("Could not read seen quests from {}: {}", file, e.toString());
        }
    }

    /** Writes the seen set when it changed since the last save. */
    public void save() {
        if (!dirty || file == null) {
            return;
        }
        JsonObject quests = new JsonObject();
        seen.entrySet().stream()
                .sorted(Map.Entry.comparingByKey(Identifier::compareTo))
                .forEach(entry -> quests.addProperty(entry.getKey().toString(), entry.getValue().name().toLowerCase(Locale.ROOT)));
        JsonObject root = new JsonObject();
        root.addProperty("version", 1);
        root.add("quests", quests);
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, GSON.toJson(root), StandardCharsets.UTF_8);
            dirty = false;
        } catch (IOException e) {
            LOGGER.warn("Could not save seen quests to {}: {}", file, e.toString());
        }
    }

    private static @Nullable Stage parseStage(String name) {
        for (Stage stage : Stage.values()) {
            if (stage.name().equalsIgnoreCase(name)) {
                return stage;
            }
        }
        return null;
    }

    /** A file name safe on every OS for a server address or world folder. */
    public static String sanitize(String key) {
        String clean = key.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]+", "_");
        if (clean.isEmpty() || clean.chars().allMatch(c -> c == '.')) {
            return "unknown";
        }
        return clean.length() > 80 ? clean.substring(0, 80) : clean;
    }
}
