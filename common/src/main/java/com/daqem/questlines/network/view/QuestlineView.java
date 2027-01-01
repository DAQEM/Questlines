package com.daqem.questlines.network.view;

import com.daqem.questlines.book.Appearance;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStackTemplate;

import java.util.List;
import java.util.Optional;

/**
 * Client-side view of one questline. {@code completed} is decided by the server (see
 * {@code QuestStates.isQuestlineCompleted}), which also counts the quests this player cannot see.
 */
public record QuestlineView(
        Identifier id,
        Component title,
        List<Component> description,
        Optional<ItemStackTemplate> icon,
        int order,
        Optional<Identifier> category,
        Optional<Identifier> focus,
        Appearance appearance,
        boolean completed
) {
    public QuestlineView(Identifier id, Component title, List<Component> description, Optional<ItemStackTemplate> icon, int order,
                         Optional<Identifier> category, Optional<Identifier> focus) {
        this(id, title, description, icon, order, category, focus, Appearance.NONE, false);
    }


    public static final StreamCodec<RegistryFriendlyByteBuf, QuestlineView> STREAM_CODEC = StreamCodec.composite(
            Identifier.STREAM_CODEC, QuestlineView::id,
            ViewCodecs.TEXT, QuestlineView::title,
            ViewCodecs.LINES, QuestlineView::description,
            ViewCodecs.ICON, QuestlineView::icon,
            ByteBufCodecs.VAR_INT, QuestlineView::order,
            Identifier.STREAM_CODEC.apply(ByteBufCodecs::optional), QuestlineView::category,
            Identifier.STREAM_CODEC.apply(ByteBufCodecs::optional), QuestlineView::focus,
            Appearance.STREAM_CODEC.cast(), QuestlineView::appearance,
            ByteBufCodecs.BOOL, QuestlineView::completed,
            QuestlineView::new
    );
}
