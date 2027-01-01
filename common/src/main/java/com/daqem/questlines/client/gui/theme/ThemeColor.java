package com.daqem.questlines.client.gui.theme;

import com.daqem.questlines.progress.QuestState;

import org.jetbrains.annotations.Nullable;
import java.util.Locale;

/**
 * Color tokens of a theme. Each token's JSON key is its lower-case name (state colors are nested:
 * {@code "states": {"locked": {"ring": "#7C8090"}}}, editor colors likewise: {@code "editor": {"panel": "#22242C"}});
 * the default is the original Questlines look, which is the {@code questlines:vanilla} theme.
 * <p>
 * The editor palette is optional: {@code editor.background}, {@code editor.panel}, {@code editor.bar},
 * {@code editor.dialog}, {@code editor.text}, {@code editor.text_muted}, {@code editor.text_dim}, {@code editor.accent},
 * {@code editor.accent_dark}, {@code editor.selection}, {@code editor.error}, {@code editor.error_mark},
 * {@code editor.warning}, {@code editor.warning_mark}, {@code editor.success} and {@code editor.scroll_thumb}. Unset, the surfaces keep the editor's
 * own dark colors and the text and accent tokens follow {@code text_light}, {@code text_muted}, {@code text_disabled},
 * {@code gold} and {@code gold_dark} (see {@link #follows}).
 */
public enum ThemeColor {
    // Text
    TEXT_DARK(0xFF3B2F2F),
    TEXT_MUTED(0xFF8A7A68),
    TEXT_LIGHT(0xFFF5EDE0),
    TEXT_WHITE(0xFFFFFFFF),
    TEXT_DISABLED(0xFFC4C6CE),
    TEXT_SUCCESS(0xFF2F6F44),
    OBJECTIVE_DONE(0xFF3C8C55),
    HEADER_TEXT(0xFF33364A),
    HEADER_TITLE(0xFF1E1A1A),
    ENTRY_TEXT(0xFFFFFFFF),
    ENTRY_TEXT_SELECTED(0xFF3B2F2F),
    BUTTON_TEXT(0xFFFFFFFF),
    BUTTON_GOLD_TEXT(0xFF3B2F2F),
    CATEGORY_TEXT(0xFFE8B84A),
    /** Text on the state pill in the detail panel, drawn on the state's ring color. */
    STATUS_PILL_TEXT(0xFFFFFFFF),
    /** Text on tag pills such as "Optional", drawn on the paper edge color. */
    TAG_TEXT(0xFF3B2F2F),
    /** The admin view's prefix in the book title. */
    ADMIN_TEXT(0xFFA03030),
    /** Party members that are online (a filled square) and offline (a hollow one). */
    ONLINE(0xFF3F9F4F),
    OFFLINE(0xFF9A9A9A),
    // Accents and lines
    GOLD(0xFFE8B84A),
    GOLD_DARK(0xFFB07F22),
    OUTLINE(0xFF1E1A1A),
    FOCUS(0xFF2F6FE0),
    PAPER_EDGE(0xFFE2B27A),
    PAPER_LINE(0xFFE3D5BE),
    GRID_MINOR(0xFFEFE5D3),
    GRID_MAJOR(0xFFE7DAC4),
    BAR_BACKGROUND(0xFFD9CCB6),
    BAR_FILL(0xFF4F94D4),
    BAR_DONE(0xFF4CAF6A),
    EDGE_LOCKED(0xFFBCB09C),
    EDGE_ACTIVE(0xFF4F94D4),
    EDGE_DONE(0xFF4CAF6A),
    EDGE_HIGHLIGHT(0xFFE8A93A),
    // Sidebar
    SEARCH_BORDER(0xFF5E6273),
    SEARCH_BACKGROUND(0xFF282B38),
    SEARCH_TEXT(0xFFFFFFFF),
    SEARCH_HINT(0xFF8C90A4),
    SIDEBAR_MUTED(0xFFA0A4B8),
    SIDEBAR_SEPARATOR(0x44C3C7D4),
    SIDEBAR_HOVER(0x22FFFFFF),
    SIDEBAR_BAR_BACKGROUND(0xFF6E7385),
    SCROLL_TRACK(0xFF5E6273),
    SCROLL_THUMB(0xFFC3C7D4),
    // Pages
    SLOT(0xFFEFE4D0),
    /** The slot a Reward Crate's reel stops on. */
    SLOT_HIGHLIGHT(0xFFFBE6A8),
    HIGHLIGHT_BACKGROUND(0xFFFFF6DC),
    CARD(0xFFFBF5EA),
    ROW_HOVER(0x16000000),
    CHOICE_HOVER(0x20000000),
    MINIMAP_BACKGROUND(0xF0F3EADA),
    MINIMAP_VIEWPORT(0x30FFFFFF),
    CANVAS_FADE(0xB7F5EDE0),
    NEW_DOT(0xFF3FC8F0),
    NEW_DOT_HIGHLIGHT(0xFFB8F2FF),
    // HUD and toasts
    HUD_BACKGROUND(0xFF101016),
    HUD_ACCENT(0xFFE8B84A),
    HUD_TEXT(0xFFE0E0E0),
    HUD_TEXT_DIM(0xFFA0A0A8),
    HUD_TEXT_DONE(0xFF7BD88F),
    HUD_TEXT_CLAIM(0xFFF6CF6A),
    TOAST_COMPLETED_HEADER(0xFFFFFF00),
    TOAST_COMPLETED_TITLE(0xFFFFFFFF),
    TOAST_UNLOCKED_HEADER(0xFF500050),
    TOAST_UNLOCKED_TITLE(0xFF000000),
    // Quest states: node ring and node fill
    STATE_LOCKED_RING(0xFF7C8090),
    STATE_LOCKED_FILL(0xFFCFC8BC),
    STATE_AVAILABLE_RING(0xFF3FA69A),
    STATE_AVAILABLE_FILL(0xFFE8FAF6),
    STATE_ACTIVE_RING(0xFF4F94D4),
    STATE_ACTIVE_FILL(0xFFFBF7EF),
    STATE_COMPLETED_RING(0xFFE8B84A),
    STATE_COMPLETED_FILL(0xFFFFF2D0),
    STATE_CLAIMED_RING(0xFF4CAF6A),
    STATE_CLAIMED_FILL(0xFFE2F2E5),
    STATE_EXCLUDED_RING(0xFF946464),
    STATE_EXCLUDED_FILL(0xFFD9C9C4),
    STATE_FAILED_RING(0xFFB04A3C),
    STATE_FAILED_FILL(0xFFF2D6CF),
    // Editor tool chrome, nested under "editor": {"panel": ...}. Text and accent tokens follow the book's text and gold
    // tokens unless a theme sets them, so a theme without an editor palette keeps today's editor.
    /** Behind the editor's canvas, sidebar and inspector. */
    EDITOR_BACKGROUND(0xFF2B2420),
    /** The inspector panel. */
    EDITOR_PANEL(0xFF3A322C),
    /** The top bar, the problems list and the stats overlay's tooltip. */
    EDITOR_BAR(0xFF1E1A1A),
    /** Editor dialogs and popups: find and replace, templates, conflicts, bulk generation. */
    EDITOR_DIALOG(0xF0201C1A),
    EDITOR_TEXT(TEXT_LIGHT),
    EDITOR_TEXT_MUTED(TEXT_MUTED),
    /** Secondary text: field labels that keep their default, notes, the questline id in the top bar. */
    EDITOR_TEXT_DIM(TEXT_DISABLED),
    /** Titles, headings, modified-field markers and hovered rows. */
    EDITOR_ACCENT(GOLD),
    /** Dialog borders. */
    EDITOR_ACCENT_DARK(GOLD_DARK),
    /** Box selection on the editor canvas (drawn translucent inside, opaque outline). */
    EDITOR_SELECTION(0xFF4F94D4),
    EDITOR_ERROR(0xFFFF7070),
    /** Small error markers next to problems and on the Problems button. */
    EDITOR_ERROR_MARK(0xFFE04040),
    EDITOR_WARNING(0xFFE8C860),
    EDITOR_WARNING_MARK(0xFFE0B040),
    /** Good values: added lines in diffs, high completion rates in the stats overlay. */
    EDITOR_SUCCESS(0xFF7CD67C),
    /** The inspector's scrollbar thumb, drawn over the panel. */
    EDITOR_SCROLL_THUMB(0x80FFFFFF);

    private static final ThemeColor[] VALUES = values();

    public final int defaultValue;
    /** Key in the theme file, with dots for nested objects. */
    public final String key;
    /**
     * The token whose value this one takes when no theme in the chain sets it, or null for a token with a fixed
     * default. Editor text and accents follow the book's tokens this way.
     */
    public final @Nullable ThemeColor follows;

    ThemeColor(ThemeColor follows) {
        this(follows.defaultValue, follows);
    }

    ThemeColor(int defaultValue) {
        this(defaultValue, null);
    }

    ThemeColor(int defaultValue, @Nullable ThemeColor follows) {
        this.defaultValue = defaultValue;
        this.follows = follows;
        String lower = name().toLowerCase(Locale.ROOT);
        if (lower.startsWith("editor_")) {
            this.key = "editor." + lower.substring("editor_".length());
        } else if (lower.startsWith("state_")) {
            String rest = lower.substring("state_".length());
            int split = rest.lastIndexOf('_');
            this.key = "states." + rest.substring(0, split) + "." + rest.substring(split + 1);
        } else {
            this.key = lower;
        }
    }

    public static ThemeColor ring(QuestState state) {
        return VALUES[STATE_LOCKED_RING.ordinal() + state.ordinal() * 2];
    }

    public static ThemeColor fill(QuestState state) {
        return VALUES[STATE_LOCKED_FILL.ordinal() + state.ordinal() * 2];
    }

    public static @Nullable ThemeColor byKey(String key) {
        for (ThemeColor color : VALUES) {
            if (color.key.equals(key)) {
                return color;
            }
        }
        return null;
    }
}
