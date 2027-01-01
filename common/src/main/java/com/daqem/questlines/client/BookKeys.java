package com.daqem.questlines.client;

import com.daqem.knot.Knot;
import com.daqem.questlines.client.config.QuestlinesClientConfig;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Every quest book and editor shortcut as a key mapping in the Questlines controls category, so players can rebind them.
 * Some shortcuts need a modifier held as well (Alt for history, Ctrl for editor commands by default). Vanilla key
 * mappings, and so Fabric's and Knot's, cannot carry a modifier (only NeoForge's can), so the modifier is a client config
 * option per shortcut ({@code keys} in {@code questlines-client.yaml}, also in the Questlines config screen). Every
 * on-screen hint reads the live binding, key and modifier, through {@link Binding#label()}.
 */
public final class BookKeys {

    /** Modifier a binding needs. {@link #NONE} means neither Ctrl nor Alt may be held. */
    public enum Modifier {
        NONE,
        ALT,
        CTRL,
        SHIFT;

        /**
         * Whether the held modifiers satisfy this one. {@link #NONE} ignores Shift (so typing a capital letter still
         * counts) unless {@code shiftTaken}: another shortcut on the same key wants Shift, and gets it.
         */
        public boolean matches(boolean alt, boolean ctrl, boolean shift, boolean shiftTaken) {
            return switch (this) {
                case NONE -> !alt && !ctrl && !(shift && shiftTaken);
                case ALT -> alt;
                case CTRL -> ctrl;
                case SHIFT -> shift && !alt && !ctrl;
            };
        }
    }

    /** A shortcut's name (the {@code key.questlines.<name>} mapping and its config option), default key and modifier. */
    public record Default(String name, int key, Modifier modifier) {
    }

    /** Every shortcut with its defaults, in controls-list order. */
    public static final List<Default> DEFAULTS = List.of(
            new Default("fit", InputConstants.KEY_F, Modifier.NONE),
            new Default("next_quest", InputConstants.KEY_N, Modifier.NONE),
            new Default("home", InputConstants.KEY_H, Modifier.NONE),
            new Default("list_view", InputConstants.KEY_L, Modifier.NONE),
            new Default("minimap", InputConstants.KEY_M, Modifier.NONE),
            new Default("recipes", InputConstants.KEY_R, Modifier.NONE),
            new Default("search", InputConstants.KEY_SLASH, Modifier.NONE),
            new Default("history_back", InputConstants.KEY_LEFT, Modifier.ALT),
            new Default("history_forward", InputConstants.KEY_RIGHT, Modifier.ALT),
            new Default("navigate_up", InputConstants.KEY_UP, Modifier.NONE),
            new Default("navigate_down", InputConstants.KEY_DOWN, Modifier.NONE),
            new Default("navigate_left", InputConstants.KEY_LEFT, Modifier.NONE),
            new Default("navigate_right", InputConstants.KEY_RIGHT, Modifier.NONE),
            new Default("open", InputConstants.KEY_RETURN, Modifier.NONE),
            new Default("themes", InputConstants.KEY_T, Modifier.NONE),
            new Default("editor_undo", InputConstants.KEY_Z, Modifier.CTRL),
            new Default("editor_redo", InputConstants.KEY_Y, Modifier.CTRL),
            new Default("editor_publish", InputConstants.KEY_S, Modifier.CTRL),
            new Default("editor_duplicate", InputConstants.KEY_D, Modifier.CTRL),
            new Default("editor_delete", InputConstants.KEY_DELETE, Modifier.NONE),
            new Default("editor_generate", InputConstants.KEY_G, Modifier.CTRL),
            new Default("editor_stats", InputConstants.KEY_I, Modifier.CTRL),
            new Default("editor_find", InputConstants.KEY_F, Modifier.CTRL),
            new Default("editor_templates", InputConstants.KEY_T, Modifier.CTRL));

    public record Binding(KeyMapping mapping, Default defaults) {

        /** The modifier the player chose in the client config, the default until the config is loaded. */
        public Modifier modifier() {
            var entry = QuestlinesClientConfig.KEY_MODIFIERS.get(defaults.name());
            Modifier chosen = entry == null ? null : entry.get();
            return chosen != null ? chosen : defaults.modifier();
        }

        public boolean matches(KeyEvent event) {
            if (!mapping.matches(event)) {
                return false;
            }
            Modifier modifier = modifier();
            boolean shiftTaken = modifier == Modifier.NONE && event.hasShiftDown() && ALL.stream()
                    .anyMatch(other -> other != this && other.modifier() == Modifier.SHIFT && other.mapping.matches(event));
            return modifier.matches(event.hasAltDown(), event.hasControlDown(), event.hasShiftDown(), shiftTaken);
        }

        /** The current binding as shown in hints, for example "F", "Alt+Left Arrow" or "Ctrl+Z". */
        public Component label() {
            Component key = mapping.getTranslatedKeyMessage();
            return switch (modifier()) {
                case NONE -> key;
                case ALT -> Component.translatable("questlines.key.with_alt", key);
                case CTRL -> Component.translatable("questlines.key.with_ctrl", key);
                case SHIFT -> Component.translatable("questlines.key.with_shift", key);
            };
        }
    }

    private static final List<Binding> ALL = new ArrayList<>();

    public static Binding FIT;
    public static Binding NEXT_QUEST;
    public static Binding HOME;
    public static Binding LIST_VIEW;
    public static Binding MINIMAP;
    public static Binding RECIPES;
    public static Binding SEARCH;
    public static Binding HISTORY_BACK;
    public static Binding HISTORY_FORWARD;
    public static Binding NAVIGATE_UP;
    public static Binding NAVIGATE_DOWN;
    public static Binding NAVIGATE_LEFT;
    public static Binding NAVIGATE_RIGHT;
    public static Binding OPEN;
    public static Binding THEMES;
    public static Binding EDITOR_UNDO;
    public static Binding EDITOR_REDO;
    public static Binding EDITOR_PUBLISH;
    public static Binding EDITOR_DUPLICATE;
    public static Binding EDITOR_DELETE;
    public static Binding EDITOR_GENERATE;
    public static Binding EDITOR_STATS;
    public static Binding EDITOR_FIND;
    public static Binding EDITOR_TEMPLATES;

    private BookKeys() {
    }

    static void register(KeyMapping.Category category) {
        FIT = register(category, "fit");
        NEXT_QUEST = register(category, "next_quest");
        HOME = register(category, "home");
        LIST_VIEW = register(category, "list_view");
        MINIMAP = register(category, "minimap");
        RECIPES = register(category, "recipes");
        SEARCH = register(category, "search");
        HISTORY_BACK = register(category, "history_back");
        HISTORY_FORWARD = register(category, "history_forward");
        NAVIGATE_UP = register(category, "navigate_up");
        NAVIGATE_DOWN = register(category, "navigate_down");
        NAVIGATE_LEFT = register(category, "navigate_left");
        NAVIGATE_RIGHT = register(category, "navigate_right");
        OPEN = register(category, "open");
        THEMES = register(category, "themes");
        EDITOR_UNDO = register(category, "editor_undo");
        EDITOR_REDO = register(category, "editor_redo");
        EDITOR_PUBLISH = register(category, "editor_publish");
        EDITOR_DUPLICATE = register(category, "editor_duplicate");
        EDITOR_DELETE = register(category, "editor_delete");
        EDITOR_GENERATE = register(category, "editor_generate");
        EDITOR_STATS = register(category, "editor_stats");
        EDITOR_FIND = register(category, "editor_find");
        EDITOR_TEMPLATES = register(category, "editor_templates");
    }

    private static Binding register(KeyMapping.Category category, String name) {
        Default defaults = DEFAULTS.stream().filter(entry -> entry.name().equals(name)).findFirst().orElseThrow();
        KeyMapping mapping = new KeyMapping("key.questlines." + name, InputConstants.Type.KEYBOARD, defaults.key(), category, 10 + ALL.size());
        Knot.KEY_MAPPING_REGISTRY.register(mapping);
        Binding binding = new Binding(mapping, defaults);
        ALL.add(binding);
        return binding;
    }

    /** Keys only used while a Questlines screen is open, for loaders that can scope key conflicts to screens. */
    public static List<Binding> screenKeys() {
        return Collections.unmodifiableList(ALL);
    }
}
