package com.daqem.questlines.network;

import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Stream codecs shared by the packets and view records.
 */
public final class NetworkCodecs {

    private NetworkCodecs() {
    }

    /**
     * An enum as its ordinal. Client and server always run the same version, so an unknown ordinal means a broken or
     * hostile sender: decoding fails instead of picking some other constant.
     */
    public static <E extends Enum<E>> StreamCodec<ByteBuf, E> ofEnum(Class<E> type) {
        E[] values = type.getEnumConstants();
        return ByteBufCodecs.VAR_INT.map(id -> {
            if (id < 0 || id >= values.length) {
                throw new DecoderException("Unknown " + type.getSimpleName() + " id " + id);
            }
            return values[id];
        }, Enum::ordinal);
    }
}
