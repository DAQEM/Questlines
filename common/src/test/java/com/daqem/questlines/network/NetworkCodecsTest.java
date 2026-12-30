package com.daqem.questlines.network;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** The one policy for enums on the wire: ordinals, and unknown ordinals fail to decode. */
class NetworkCodecsTest {

    private enum Colour { RED, GREEN, BLUE }

    private static final StreamCodec<ByteBuf, Colour> CODEC = NetworkCodecs.ofEnum(Colour.class);

    @Test
    void enumsTravelAsTheirOrdinal() {
        for (Colour colour : Colour.values()) {
            ByteBuf buf = Unpooled.buffer();
            CODEC.encode(buf, colour);
            assertEquals(colour.ordinal(), new FriendlyByteBuf(buf.copy()).readVarInt());
            assertEquals(colour, CODEC.decode(buf));
        }
    }

    @Test
    void unknownOrdinalsAreRejected() {
        for (int id : new int[]{3, 99, -1}) {
            ByteBuf buf = Unpooled.buffer();
            new FriendlyByteBuf(buf).writeVarInt(id);
            DecoderException error = assertThrows(DecoderException.class, () -> CODEC.decode(buf));
            assertEquals("Unknown Colour id " + id, error.getMessage());
        }
    }
}
