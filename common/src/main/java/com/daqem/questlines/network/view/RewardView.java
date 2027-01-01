package com.daqem.questlines.network.view;

import com.daqem.questlines.network.NetworkCodecs;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStackTemplate;

import java.util.List;
import java.util.Optional;

/**
 * What a client knows about a reward, including selectable choices or table preview entries with chances.
 * {@code item} is the item the player receives ({@code count} of it) for item and crate rewards, and empty for every
 * other reward; recipe viewers list only those as outputs, while {@code icon} is what the book draws.
 */
public record RewardView(
        Component text,
        Optional<ItemStackTemplate> icon,
        int count,
        Kind kind,
        List<Option> options,
        Optional<ItemStackTemplate> item
) {

    public enum Kind {
        SIMPLE,
        CHOICE,
        RANDOM,
        TABLE
    }

    /**
     * One option of a choice reward or one preview entry of a reward table.
     * {@code chance} is in {@code [0, 1]} for weighted random tables, or negative when not applicable.
     */
    public record Option(Component text, Optional<ItemStackTemplate> icon, int count, float chance, Optional<ItemStackTemplate> item) {

        public static final StreamCodec<RegistryFriendlyByteBuf, Option> STREAM_CODEC = StreamCodec.composite(
                ViewCodecs.TEXT, Option::text,
                ViewCodecs.ICON, Option::icon,
                ByteBufCodecs.VAR_INT, Option::count,
                ByteBufCodecs.FLOAT, Option::chance,
                ViewCodecs.ICON, Option::item,
                Option::new
        );

        /** An option that gives no item. */
        public Option(Component text, Optional<ItemStackTemplate> icon, int count, float chance) {
            this(text, icon, count, chance, Optional.empty());
        }
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, RewardView> STREAM_CODEC = StreamCodec.composite(
            ViewCodecs.TEXT, RewardView::text,
            ViewCodecs.ICON, RewardView::icon,
            ByteBufCodecs.VAR_INT, RewardView::count,
            NetworkCodecs.ofEnum(Kind.class), RewardView::kind,
            Option.STREAM_CODEC.apply(ByteBufCodecs.list()), RewardView::options,
            ViewCodecs.ICON, RewardView::item,
            RewardView::new
    );

    /** A reward that gives no item. */
    public RewardView(Component text, Optional<ItemStackTemplate> icon, int count) {
        this(text, icon, count, Kind.SIMPLE, List.of(), Optional.empty());
    }

    /** A reward with choices or a table that gives no item itself. */
    public RewardView(Component text, Optional<ItemStackTemplate> icon, int count, Kind kind, List<Option> options) {
        this(text, icon, count, kind, options, Optional.empty());
    }

    /** Whether the player receives {@link #item()}, which recipe viewers show as an output. */
    public boolean givesItem() {
        return item.isPresent();
    }
}
