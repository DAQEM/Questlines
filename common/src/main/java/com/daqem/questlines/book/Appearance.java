package com.daqem.questlines.book;

import com.daqem.questlines.network.NetworkCodecs;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * How the book or one questline looks: the theme packmakers chose, the themes players may switch to, and the canvas
 * background. Themes are client resources ({@code assets/<ns>/questlines/themes/<name>.json}), so the server only
 * passes the ids on.
 *
 * @param theme      theme of the book or questline, empty to inherit (questline from book, book from the client default)
 * @param themes     themes players may pick in the book; empty allows every installed theme. Only read from the book
 * @param background canvas background, empty to inherit (questline from book) or to draw the theme's paper and grid
 */
public record Appearance(Optional<Identifier> theme, List<Identifier> themes, Optional<CanvasBackground> background) {

    public static final Appearance NONE = new Appearance(Optional.empty(), List.of(), Optional.empty());

    public static final StreamCodec<ByteBuf, Appearance> STREAM_CODEC = StreamCodec.composite(
            Identifier.STREAM_CODEC.apply(ByteBufCodecs::optional), Appearance::theme,
            Identifier.STREAM_CODEC.apply(ByteBufCodecs.list()), Appearance::themes,
            CanvasBackground.STREAM_CODEC.apply(ByteBufCodecs::optional), Appearance::background,
            Appearance::new
    );

    public Appearance {
        themes = List.copyOf(themes);
    }

    /**
     * A canvas background texture.
     *
     * @param texture full texture path, for example {@code mypack:textures/gui/questlines/nether.png}
     * @param mode    whether the texture repeats and moves with the map, or is stretched over the canvas
     * @param size    size of one tile in map pixels at zoom 1 (tile mode)
     * @param grid    whether the theme's grid is still drawn on top
     */
    public record CanvasBackground(Identifier texture, Mode mode, int size, boolean grid) {

        public static final int DEFAULT_SIZE = 64;

        public static final StreamCodec<ByteBuf, CanvasBackground> STREAM_CODEC = StreamCodec.composite(
                Identifier.STREAM_CODEC, CanvasBackground::texture,
                NetworkCodecs.ofEnum(Mode.class), CanvasBackground::mode,
                ByteBufCodecs.VAR_INT, CanvasBackground::size,
                ByteBufCodecs.BOOL, CanvasBackground::grid,
                CanvasBackground::new
        );

        public enum Mode {
            TILE,
            STRETCH;

            /** Reads {@code mode}: a constant name, or {@code repeat} for tile and {@code fill} for stretch. */
            public static Mode parse(String name) {
                return switch (name.trim().toLowerCase(Locale.ROOT)) {
                    case "repeat" -> TILE;
                    case "fill" -> STRETCH;
                    default -> BookEnums.parse(values(), "mode", name);
                };
            }
        }
    }
}
