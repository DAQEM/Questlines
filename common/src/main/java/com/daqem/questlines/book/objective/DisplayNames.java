package com.daqem.questlines.book.objective;

import com.daqem.questlines.book.parse.ParseContext;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * Display names for game content that quests name by id. Each uses the game's own translation key and falls back to
 * the id's path made readable, for content from mods without a name.
 */
public final class DisplayNames {

    private DisplayNames() {
    }

    /** An advancement's title, for example "Stone Age" for {@code minecraft:story/mine_stone}. */
    public static Component advancement(Identifier id) {
        return Component.translatableWithFallback("advancements." + id.getPath().replace('/', '.') + ".title",
                ParseContext.prettify(id.getPath()));
    }

    /** A dimension's name, for example "The Nether" for {@code minecraft:the_nether}. */
    public static Component dimension(Identifier id) {
        return Component.translatableWithFallback("dimension." + id.getNamespace() + "." + id.getPath().replace('/', '.'),
                ParseContext.prettify(id.getPath()));
    }
}
