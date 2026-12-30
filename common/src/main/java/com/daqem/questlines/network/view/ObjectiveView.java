package com.daqem.questlines.network.view;

import com.daqem.questlines.book.objective.ObjectiveKind;
import com.daqem.questlines.book.objective.ObjectiveUnit;
import com.daqem.questlines.network.NetworkCodecs;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStackTemplate;

import java.util.List;
import java.util.Optional;

/**
 * What a client knows about an objective. {@code kind == MANUAL} means the quest book shows a submit or check button.
 *
 * @param icons every icon of a tag or multi-target objective, which the quest book cycles through; empty when the
 *              objective has a single icon
 * @param unit  what {@code count} measures, for showing progress ({@link ObjectiveUnit#progress})
 */
public record ObjectiveView(String id, Component text, Optional<ItemStackTemplate> icon, int count, ObjectiveKind kind, boolean optional,
                            List<ItemStackTemplate> icons, ObjectiveUnit unit) {

    public ObjectiveView(String id, Component text, Optional<ItemStackTemplate> icon, int count, ObjectiveKind kind, boolean optional) {
        this(id, text, icon, count, kind, optional, List.of(), ObjectiveUnit.COUNT);
    }

    /** The progress text for {@code current} of this objective's count: {@code 3/10}, or fluid as {@code 1.5 / 4 B}. */
    public Component progress(int current) {
        return unit.progress(current, count);
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, ObjectiveView> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, ObjectiveView::id,
            ViewCodecs.TEXT, ObjectiveView::text,
            ViewCodecs.ICON, ObjectiveView::icon,
            ByteBufCodecs.VAR_INT, ObjectiveView::count,
            NetworkCodecs.ofEnum(ObjectiveKind.class), ObjectiveView::kind,
            ByteBufCodecs.BOOL, ObjectiveView::optional,
            ItemStackTemplate.STREAM_CODEC.apply(ByteBufCodecs.list()), ObjectiveView::icons,
            NetworkCodecs.ofEnum(ObjectiveUnit.class), ObjectiveView::unit,
            ObjectiveView::new
    );
}
