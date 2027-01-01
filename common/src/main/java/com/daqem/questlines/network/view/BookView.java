package com.daqem.questlines.network.view;

import com.daqem.questlines.book.Appearance;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStackTemplate;

import java.util.List;
import java.util.Optional;

/**
 * Full filtered snapshot of the quest book for one player, sent on join, reload and visibility changes.
 */
public record BookView(
        Optional<Component> title,
        List<CategoryView> categories,
        List<QuestlineView> questlines,
        List<QuestView> quests,
        List<QuestProgressView> progress,
        List<ItemStackTemplate> inbox,
        Appearance appearance
) {

    public static final BookView EMPTY = new BookView(Optional.empty(), List.of(), List.of(), List.of(), List.of(), List.of(),
            Appearance.NONE);

    public static final StreamCodec<RegistryFriendlyByteBuf, BookView> STREAM_CODEC = StreamCodec.composite(
            ViewCodecs.TEXT.apply(ByteBufCodecs::optional), BookView::title,
            CategoryView.STREAM_CODEC.apply(ByteBufCodecs.list()), BookView::categories,
            QuestlineView.STREAM_CODEC.apply(ByteBufCodecs.list()), BookView::questlines,
            QuestView.STREAM_CODEC.apply(ByteBufCodecs.list()), BookView::quests,
            QuestProgressView.STREAM_CODEC.apply(ByteBufCodecs.list()), BookView::progress,
            ItemStackTemplate.STREAM_CODEC.apply(ByteBufCodecs.list()), BookView::inbox,
            Appearance.STREAM_CODEC.cast(), BookView::appearance,
            BookView::new
    );
}
