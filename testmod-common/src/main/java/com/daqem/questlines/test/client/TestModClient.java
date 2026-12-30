package com.daqem.questlines.test.client;

import com.daqem.knot.Knot;
import com.daqem.knot.client.viewer.RecipeViewer;
import com.daqem.questlines.client.BookKeys;
import com.daqem.questlines.client.gui.QuestlineCompleteCard;
import com.daqem.questlines.client.gui.book.BookPanelScreen;
import com.daqem.questlines.client.gui.editor.BulkGenerateScreen;
import com.daqem.questlines.client.gui.editor.EditorScreen;
import com.daqem.questlines.client.data.ClientQuestData;
import com.daqem.questlines.client.gui.book.QuestBookScreen;
import com.daqem.questlines.client.gui.packmaker.PackmakerClient;
import com.daqem.questlines.client.lang.TranslatedLines;
import com.daqem.questlines.network.view.ObjectiveView;
import com.daqem.questlines.network.view.RewardView;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.test.TestMod;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.daqem.questlines.client.config.QuestlinesClientConfig;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import com.daqem.questlines.client.integration.viewer.QuestRewardRecipes;
import net.minecraft.world.item.Items;

/**
 * Client side of the test mod: writes what the quest book shows to {@code questlines_test/book_state.json} and what
 * the editor shows to {@code questlines_test/editor_state.json} in the client's game directory, so mc-test scenarios
 * can check UI state with {@code fs.read}. Scenarios change client settings by writing
 * {@code questlines_test/client_request.txt} with {@code fs.write}: one {@code key=value} per line, {@code theme=<id>},
 * {@code text_scale=<number>}, {@code rebind=<key mapping>=<key name>}, {@code modifier=<shortcut>=<NONE|ALT|CTRL|SHIFT>},
 * {@code viewer_click=<quest rewards entry id>} or {@code clear_overlays=<token>}. The last removes every toast and chat
 * line, so snapshots need not wait for them to fade, and reports {@code cleared=<token>;} in the book state once done.
 */
public final class TestModClient {

    private static String last = "";
    /** The token of the last {@code clear_overlays} request, reported in the book state. */
    private static String cleared = "";
    private static String lastEditor = "";

    private TestModClient() {
    }

    private static String flat(JsonElement value) {
        if (value.isJsonArray()) {
            // Every element ends with '|', so "id|" matches a whole list entry.
            StringBuilder joined = new StringBuilder();
            for (JsonElement element : value.getAsJsonArray()) {
                joined.append(element.getAsString()).append('|');
            }
            return joined.toString();
        }
        return value.getAsString();
    }

    /** Applies and deletes the settings request file, if a scenario wrote one. */
    private static void applyRequests(Minecraft minecraft) {
        Path file = minecraft.gameDirectory.toPath().resolve("questlines_test").resolve("client_request.txt");
        if (!Files.isRegularFile(file)) {
            return;
        }
        try {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                int split = line.indexOf('=');
                if (split < 0) {
                    continue;
                }
                String key = line.substring(0, split).trim();
                String value = line.substring(split + 1).trim();
                switch (key) {
                    case "theme" -> QuestlinesClientConfig.THEME.set(value);
                    case "text_scale" -> QuestlinesClientConfig.TEXT_SCALE.set(Double.parseDouble(value));
                    case "viewer_click" -> clickViewerEntry(value);
                    case "clear_overlays" -> {
                        minecraft.gui.toastManager().clear();
                        minecraft.gui.hud.getChat().clearMessages(false);
                        cleared = value;
                    }
                    case "rebind" -> {
                        int at = value.indexOf('=');
                        KeyMapping mapping = KeyMapping.get(value.substring(0, at));
                        if (mapping != null) {
                            mapping.setKey(InputConstants.getKey(value.substring(at + 1)));
                            KeyMapping.resetMapping();
                            minecraft.options.save();
                        }
                    }
                    case "modifier" -> {
                        int at = value.indexOf('=');
                        var entry = QuestlinesClientConfig.KEY_MODIFIERS.get(value.substring(0, at));
                        if (entry != null) {
                            entry.set(BookKeys.Modifier.valueOf(value.substring(at + 1)));
                        }
                    }
                    default -> TestMod.LOGGER.warn("Unknown client request {}", key);
                }
            }
            QuestlinesClientConfig.CONFIG.save();
            Files.delete(file);
        } catch (IOException | RuntimeException e) {
            TestMod.LOGGER.warn("Could not apply client request: {}", e.toString());
        }
    }

    private static String viewerState = "none";

    /**
     * Whether the "Quest rewards" recipe viewer category is registered with Knot's bridge, and how many entries the
     * viewers list now (Knot's snapshot, which only changes when Questlines refreshes the category):
     * {@code registered:<entries>:<vault item reward listed>;viewerXp=<vault xp reward listed>;viewerProbe=<the
     * knot_next reload probe's reward listed>}. Checked once a second.
     */
    private static String viewer(Minecraft minecraft) {
        if (minecraft.level == null || minecraft.level.getGameTime() % 20 != 0) {
            return viewerState;
        }
        if (category() == null) {
            viewerState = "none";
            return viewerState;
        }
        var recipes = RecipeViewer.recipes(QuestRewardRecipes.CATEGORY);
        boolean vault = recipes.stream().anyMatch(recipe -> recipe.id().toString().equals("questlines_test:integrations/vault/reward_0")
                && recipe.output().getCount() == 3);
        boolean xp = recipes.stream().anyMatch(recipe -> recipe.id().toString().equals("questlines_test:integrations/vault/reward_1"));
        boolean probe = recipes.stream().anyMatch(recipe -> recipe.id().toString().equals("questlines_test:integrations/knot_next_probe/reward_0")
                && recipe.output().is(Items.NAUTILUS_SHELL));
        viewerState = "registered:" + recipes.size() + ":" + vault + ";viewerXp=" + xp + ";viewerProbe=" + probe;
        return viewerState;
    }

    /** The registered category, read from Knot's bridge as JEI and REI get it. */
    private static RecipeViewer.Category category() {
        try {
            Field field = RecipeViewer.class.getDeclaredField("categories");
            field.setAccessible(true);
            return (RecipeViewer.Category) ((Map<?, ?>) field.get(null)).get(QuestRewardRecipes.CATEGORY);
        } catch (ReflectiveOperationException | ClassCastException e) {
            return null;
        }
    }

    /** Runs the category's click handler for an entry, as JEI and REI do when its label is clicked. */
    private static void clickViewerEntry(String id) {
        var category = category();
        var recipe = RecipeViewer.recipes(QuestRewardRecipes.CATEGORY).stream()
                .filter(entry -> entry.id().toString().equals(id)).findFirst();
        if (category == null || category.onClick() == null || recipe.isEmpty()) {
            TestMod.LOGGER.warn("No clickable viewer entry {}", id);
            return;
        }
        category.onClick().accept(recipe.get());
    }

    public static void init() {
        Knot.Events.Client.Tick.CLIENT_POST.register(TestModClient::tick);
    }

    /**
     * The client's own state and objective counts of the selected quest, as "selState=ACTIVE;selCounts=logs:2|stone:0|;",
     * so multi-client scenarios can see progress made by someone else arrive in an open book.
     */
    private static void appendSelected(StringBuilder state, String selected) {
        Identifier id = Identifier.tryParse(selected);
        QuestView quest = id == null ? null : ClientQuestData.quest(id);
        if (quest == null) {
            return;
        }
        state.append("selState=").append(ClientQuestData.state(id)).append(';');
        state.append("selCounts=");
        for (ObjectiveView objective : quest.objectives()) {
            state.append(objective.id()).append(':').append(ClientQuestData.count(id, objective.id())).append('|');
        }
        state.append(';');
        appendShownTexts(state, id, quest);
    }

    /**
     * What the detail panel shows of the selected quest: progress texts as "selProgress=~water:1.5 / 2 B~;", the
     * description lines after book translations as "selDesc=~line~---~line~;" with "selDescBold" and "selDescLinks"
     * telling whether Markdown was rendered, and reward texts as "selRewards=~text~;".
     */
    private static void appendShownTexts(StringBuilder state, Identifier id, QuestView quest) {
        state.append("selProgress=~");
        for (ObjectiveView objective : quest.objectives()) {
            int count = Math.min(objective.count(), ClientQuestData.count(id, objective.id()));
            state.append(objective.id()).append(':').append(objective.progress(count).getString()).append('~');
        }
        state.append(';');
        boolean[] styled = new boolean[2];
        state.append("selDesc=~");
        for (Component line : TranslatedLines.expand(quest.description(), id)) {
            state.append(line.getString().replace(';', ',')).append('~');
            line.<Object>visitUnbounded((style, text) -> {
                styled[0] |= style.isBold() && !text.isEmpty();
                styled[1] |= style.getClickEvent() != null && !text.isEmpty();
                return Optional.empty();
            }, Style.EMPTY);
        }
        state.append(";selDescBold=").append(styled[0]).append(";selDescLinks=").append(styled[1]).append(';');
        state.append("selRewards=~");
        for (RewardView reward : quest.rewards()) {
            state.append(reward.text().getString().replace(';', ',')).append('~');
        }
        state.append(';');
    }

    /**
     * The ids of every quest of the open questline, as "lineQuests=~ns:a~ns:b~;". The '~' keeps these entries apart
     * from the "id|" entries of the other lists, which scenarios match on.
     */
    private static void appendQuestline(StringBuilder state, String questline) {
        Identifier id = Identifier.tryParse(questline);
        if (id == null) {
            return;
        }
        state.append("lineQuests=~");
        for (QuestView quest : ClientQuestData.questsIn(id)) {
            state.append(quest.id()).append('~');
        }
        state.append(';');
    }

    private static String lastPackmaker = "";

    private static void tick(Minecraft minecraft) {
        applyRequests(minecraft);
        writePackmakerState(minecraft);
        editor(minecraft);
        book(minecraft);
    }

    /** The open editor's state, see {@link EditorScreen#describeState()}, in {@code questlines_test/editor_state.json}. */
    private static void editor(Minecraft minecraft) {
        StringBuilder state = new StringBuilder(";");
        if (minecraft.gui.screen() instanceof EditorScreen editor) {
            state.append("editor=true;modal=").append(editor.hasModal()).append(';');
            JsonObject json = JsonParser.parseString(editor.describeState()).getAsJsonObject();
            for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
                state.append(entry.getKey()).append('=').append(flat(entry.getValue())).append(';');
            }
        } else {
            state.append("editor=false;");
        }
        if (state.toString().equals(lastEditor)) {
            return;
        }
        lastEditor = state.toString();
        write(minecraft, "editor_state.json", lastEditor);
    }

    private static void write(Minecraft minecraft, String name, String text) {
        Path file = minecraft.gameDirectory.toPath().resolve("questlines_test").resolve(name);
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, text, StandardCharsets.UTF_8);
        } catch (IOException e) {
            TestMod.LOGGER.warn("Could not write {}: {}", name, e.toString());
        }
    }

    private static void book(Minecraft minecraft) {
        // Flat "key=value;" pairs so scenarios can match them with contains() without JSON quoting.
        StringBuilder state = new StringBuilder(";");
        if (minecraft.gui.screen() instanceof QuestBookScreen book) {
            state.append("open=true;");
            JsonObject json = JsonParser.parseString(book.describeState()).getAsJsonObject();
            for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
                state.append(entry.getKey()).append('=').append(flat(entry.getValue())).append(';');
            }
            appendSelected(state, json.get("selected").getAsString());
            appendQuestline(state, json.get("questline").getAsString());
        } else {
            var card = QuestlineCompleteCard.current();
            state.append("open=false;card=").append(card == null ? "none" : card.id()).append(';');
            if (minecraft.gui.screen() instanceof BookPanelScreen panel) {
                state.append(panel.describeState());
            }
        }
        state.append("cleared=").append(cleared).append(';');
        // The client config is applied by a file watcher, so scenarios that write it wait for these before snapshots.
        state.append("hudMaxQuests=").append(QuestlinesClientConfig.HUD_MAX_QUESTS.get()).append(';');
        state.append("progressActionbar=").append(QuestlinesClientConfig.PROGRESS_ACTIONBAR.get()).append(';');
        state.append("viewer=").append(viewer(minecraft)).append(';');
        if (state.toString().equals(last)) {
            return;
        }
        last = state.toString();
        Path file = minecraft.gameDirectory.toPath().resolve("questlines_test").resolve("book_state.json");
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, last, StandardCharsets.UTF_8);
        } catch (IOException e) {
            TestMod.LOGGER.warn("Could not write book state: {}", e.toString());
        }
    }

    /** Playtest, stats overlay and bulk generation state for the packmaker tools scenario. */
    private static void writePackmakerState(Minecraft minecraft) {
        StringBuilder state = new StringBuilder(PackmakerClient.describe());
        state.append("screen=").append(minecraft.gui.screen() == null ? "none" : minecraft.gui.screen().getClass().getSimpleName()).append(';');
        if (minecraft.gui.screen() instanceof BulkGenerateScreen bulk) {
            state.append(bulk.describeState());
        }
        if (state.toString().equals(lastPackmaker)) {
            return;
        }
        lastPackmaker = state.toString();
        Path file = minecraft.gameDirectory.toPath().resolve("questlines_test").resolve("packmaker_state.txt");
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, lastPackmaker, StandardCharsets.UTF_8);
        } catch (IOException e) {
            TestMod.LOGGER.warn("Could not write packmaker state: {}", e.toString());
        }
    }
}
