package com.daqem.questlines.network.view;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStackTemplate;

import java.util.List;
import java.util.Optional;

/**
 * Stream codecs shared by the view records.
 */
public final class ViewCodecs {

    public static final StreamCodec<RegistryFriendlyByteBuf, Component> TEXT = ComponentSerialization.TRUSTED_STREAM_CODEC;
    public static final StreamCodec<RegistryFriendlyByteBuf, List<Component>> LINES = TEXT.apply(ByteBufCodecs.list());
    public static final StreamCodec<RegistryFriendlyByteBuf, Optional<ItemStackTemplate>> ICON =
            ItemStackTemplate.STREAM_CODEC.apply(ByteBufCodecs::optional);

    private ViewCodecs() {
    }
}
