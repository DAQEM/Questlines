package com.daqem.questlines.network.view;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;

/**
 * Client-side view of a sidebar category.
 */
public record CategoryView(Identifier id, Component title, int order, boolean collapsedByDefault) {

    public static final StreamCodec<RegistryFriendlyByteBuf, CategoryView> STREAM_CODEC = StreamCodec.composite(
            Identifier.STREAM_CODEC, CategoryView::id,
            ViewCodecs.TEXT, CategoryView::title,
            ByteBufCodecs.VAR_INT, CategoryView::order,
            ByteBufCodecs.BOOL, CategoryView::collapsedByDefault,
            CategoryView::new
    );
}
