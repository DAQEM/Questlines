package com.daqem.questlines.client.gui.theme;

import com.daqem.questlines.Questlines;
import com.daqem.questlines.book.Appearance;
import com.daqem.questlines.client.config.QuestlinesClientConfig;
import com.daqem.questlines.client.data.ClientQuestData;
import com.daqem.questlines.network.view.QuestlineView;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.Reader;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Loads themes from resource packs, {@code assets/<ns>/questlines/themes/<name>.json}, on every resource reload, and
 * picks the theme for the book, a questline, the HUD and toasts.
 */
public final class ThemeManager extends SimplePreparableReloadListener<Map<Identifier, ThemeDefinition>> {

    public static final String DIRECTORY = "questlines/themes";
    private static final FileToIdConverter FILES = FileToIdConverter.json(DIRECTORY);

    private static Map<Identifier, ThemeDefinition> themes = Map.of();

    public static Map<Identifier, ThemeDefinition> themes() {
        return themes;
    }

    /** The theme for the HUD, toasts and the book outside a questline. */
    public static ThemeDefinition forBook() {
        return forQuestline(null);
    }

    /** The theme for a questline: the player's allowed choice, else the questline's, the book's, or Parchment. */
    public static ThemeDefinition forQuestline(@Nullable Identifier questline) {
        QuestlineView line = questline == null ? null : ClientQuestData.questline(questline);
        Identifier id = ThemeSelection.choose(QuestlinesClientConfig.THEME.get(), ClientQuestData.bookAppearance(),
                line == null ? null : line.appearance(), themes.keySet());
        return themes.getOrDefault(id, ThemeDefinition.DEFAULTS);
    }

    /** Canvas background of a questline: its own, else the book's. */
    public static Optional<Appearance.CanvasBackground> background(@Nullable Identifier questline) {
        QuestlineView line = questline == null ? null : ClientQuestData.questline(questline);
        if (line != null && line.appearance().background().isPresent()) {
            return line.appearance().background();
        }
        return ClientQuestData.bookAppearance().background();
    }

    @Override
    protected @NotNull Map<Identifier, ThemeDefinition> prepare(ResourceManager manager, ProfilerFiller profiler) {
        Map<Identifier, ThemeParser.Spec> specs = new LinkedHashMap<>();
        for (Map.Entry<Identifier, Resource> entry : FILES.listMatchingResources(manager).entrySet()) {
            Identifier id = FILES.fileToId(entry.getKey());
            try (Reader reader = entry.getValue().openAsReader()) {
                JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
                specs.put(id, ThemeParser.parse(id, json));
            } catch (Exception e) {
                Questlines.API.LOGGER.warn("Questlines theme {}: could not read {}: {}", id, entry.getKey(), e.toString());
            }
        }
        return ThemeResolver.resolve(specs,
                sprite -> manager.getResource(sprite.withPath(path -> "textures/gui/sprites/" + path + ".png")).isPresent(),
                (theme, message) -> Questlines.API.LOGGER.warn("Questlines theme {}: {}", theme, message));
    }

    @Override
    protected void apply(Map<Identifier, ThemeDefinition> loaded, ResourceManager manager, ProfilerFiller profiler) {
        themes = loaded;
        Questlines.API.LOGGER.info("Loaded {} quest book themes", loaded.size());
    }
}
