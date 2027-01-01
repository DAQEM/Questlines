package com.daqem.questlines.client.gui.theme;

import com.daqem.questlines.book.QuestShape;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * GUI sprites a theme can replace. A theme's sprite prefix {@code mypack:theme/space} turns {@link #path}
 * {@code book/frame} into the sprite {@code mypack:theme/space/book/frame}, that is the texture
 * {@code assets/mypack/textures/gui/sprites/theme/space/book/frame.png}. Sprites a theme does not ship come from its
 * parent, and in the end from the defaults below.
 * <p>
 * Keys, by group (each is also a key of the {@code sprites} object, to point one sprite somewhere else):
 * <ul>
 *   <li>Book chrome: {@code book/frame}, {@code book/paper}, {@code book/inset}, {@code book/entry},
 *       {@code book/entry_hovered}, {@code book/entry_selected}, {@code book/button}, {@code book/button_hovered},
 *       {@code book/button_disabled}, {@code book/button_gold}, {@code book/button_gold_hovered}, {@code book/close},
 *       {@code book/close_hovered}, {@code book/pin}, {@code book/pin_hovered}, {@code book/pin_active},
 *       {@code book/pin_active_hovered}, {@code book/share}, {@code book/share_hovered}.</li>
 *   <li>Quest nodes, 24x24: {@code node/circle_frame}, {@code node/circle_fill}, {@code node/square_frame},
 *       {@code node/square_fill}, {@code node/diamond_frame}, {@code node/diamond_fill}, {@code node/hexagon_frame},
 *       {@code node/hexagon_fill}. The frame is tinted with the state's ring color and the fill with its fill color, so
 *       draw them white (shades of grey give a bevel); dark pixels stay dark. {@code node/glow} (32x32, white) is the
 *       halo behind claimable and selected quests.</li>
 *   <li>State badges, 9x9, drawn untinted: {@code node/lock} (locked), {@code node/alert} (available),
 *       {@code node/active} (in progress), {@code node/claim} (rewards to claim), {@code node/check} (done),
 *       {@code node/excluded} and {@code node/failed}. Give each state its own shape, not only its own color.</li>
 *   <li>Toasts: {@code toast/completed}, {@code toast/unlocked}.</li>
 * </ul>
 * The built-in High Contrast theme ships its own node frames, fills and badges
 * ({@code assets/questlines/textures/gui/sprites/theme/high_contrast/node/}, drawn by {@code tools/generate_sprites.py}).
 */
public enum ThemeSprite {
    FRAME("book/frame"),
    PAPER("book/paper"),
    INSET("book/inset"),
    ENTRY("book/entry"),
    ENTRY_HOVERED("book/entry_hovered"),
    ENTRY_SELECTED("book/entry_selected"),
    BUTTON("book/button"),
    BUTTON_HOVERED("book/button_hovered"),
    BUTTON_DISABLED("book/button_disabled"),
    BUTTON_GOLD("book/button_gold"),
    BUTTON_GOLD_HOVERED("book/button_gold_hovered"),
    CLOSE("book/close"),
    CLOSE_HOVERED("book/close_hovered"),
    PIN("book/pin"),
    PIN_HOVERED("book/pin_hovered"),
    PIN_ACTIVE("book/pin_active"),
    PIN_ACTIVE_HOVERED("book/pin_active_hovered"),
    SHARE("book/share"),
    SHARE_HOVERED("book/share_hovered"),
    GLOW("node/glow"),
    BADGE_LOCK("node/lock"),
    BADGE_ALERT("node/alert"),
    BADGE_ACTIVE("node/active"),
    BADGE_CLAIM("node/claim"),
    BADGE_CHECK("node/check"),
    BADGE_EXCLUDED("node/excluded"),
    BADGE_FAILED("node/failed"),
    CIRCLE_FRAME("node/circle_frame"),
    CIRCLE_FILL("node/circle_fill"),
    SQUARE_FRAME("node/square_frame"),
    SQUARE_FILL("node/square_fill"),
    DIAMOND_FRAME("node/diamond_frame"),
    DIAMOND_FILL("node/diamond_fill"),
    HEXAGON_FRAME("node/hexagon_frame"),
    HEXAGON_FILL("node/hexagon_fill"),
    TOAST_COMPLETED("toast/completed", Identifier.withDefaultNamespace("toast/advancement")),
    TOAST_UNLOCKED("toast/unlocked", Identifier.withDefaultNamespace("toast/recipe"));

    private static final ThemeSprite[] VALUES = values();

    /** Path below a theme's sprite prefix, also the key in a theme's {@code sprites} object. */
    public final String path;
    public final Identifier defaultSprite;

    ThemeSprite(String path) {
        this(path, Identifier.fromNamespaceAndPath("questlines", path));
    }

    ThemeSprite(String path, Identifier defaultSprite) {
        this.path = path;
        this.defaultSprite = defaultSprite;
    }

    public static ThemeSprite frame(QuestShape shape) {
        return switch (shape) {
            case CIRCLE -> CIRCLE_FRAME;
            case SQUARE -> SQUARE_FRAME;
            case DIAMOND -> DIAMOND_FRAME;
            case HEXAGON -> HEXAGON_FRAME;
        };
    }

    public static ThemeSprite fill(QuestShape shape) {
        return switch (shape) {
            case CIRCLE -> CIRCLE_FILL;
            case SQUARE -> SQUARE_FILL;
            case DIAMOND -> DIAMOND_FILL;
            case HEXAGON -> HEXAGON_FILL;
        };
    }

    public static @Nullable ThemeSprite byPath(String path) {
        for (ThemeSprite sprite : VALUES) {
            if (sprite.path.equals(path)) {
                return sprite;
            }
        }
        return null;
    }
}
