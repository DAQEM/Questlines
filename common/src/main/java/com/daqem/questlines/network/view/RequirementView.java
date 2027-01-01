package com.daqem.questlines.network.view;

import com.daqem.questlines.book.Requirement;
import com.daqem.questlines.network.NetworkCodecs;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;

/**
 * Client-side view of one requirement on a quest. {@code met} is decided by the server with the same rules that unlock
 * the quest, so the client never works it out from the partial book it can see.
 */
public record RequirementView(
        Requirement.Kind kind,
        Identifier target,
        String objective,
        Requirement.State state,
        Component label,
        boolean met
) {

    public static final StreamCodec<RegistryFriendlyByteBuf, RequirementView> STREAM_CODEC = StreamCodec.composite(
            NetworkCodecs.ofEnum(Requirement.Kind.class), RequirementView::kind,
            Identifier.STREAM_CODEC, RequirementView::target,
            ByteBufCodecs.STRING_UTF8, RequirementView::objective,
            NetworkCodecs.ofEnum(Requirement.State.class), RequirementView::state,
            ViewCodecs.TEXT, RequirementView::label,
            ByteBufCodecs.BOOL, RequirementView::met,
            RequirementView::new
    );
}
