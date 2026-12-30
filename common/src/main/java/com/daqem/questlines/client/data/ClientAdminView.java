package com.daqem.questlines.client.data;

import com.daqem.knot.Knot;
import com.daqem.questlines.network.ClientboundAdminViewPacket;
import com.daqem.questlines.network.ServerboundAdminPacket;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

/**
 * The admin view on the client: while it is active, {@link ClientQuestData} holds the viewed player's or team's book
 * and the local player's own book and progress packets are ignored. Ending the view asks the server for the local
 * player's book again.
 */
public final class ClientAdminView {

    private static @Nullable ClientboundAdminViewPacket.State state;

    private ClientAdminView() {
    }

    public static boolean active() {
        return state != null;
    }

    public static @Nullable ClientboundAdminViewPacket.State state() {
        return state;
    }

    /** Shows a view sent by the server; the state is set first so data listeners already see the admin view. */
    public static void apply(ClientboundAdminViewPacket packet) {
        state = packet.state();
        ClientQuestData.setBook(packet.book());
    }

    /** Sends an action for a quest (or for the whole target when {@code quest} is null) to the server. */
    public static void act(ServerboundAdminPacket.Action action, @Nullable Identifier quest) {
        ClientboundAdminViewPacket.State current = state;
        if (current != null) {
            Knot.NETWORKING.sendToServer(new ServerboundAdminPacket(current.target(), action, Optional.ofNullable(quest)));
        }
    }

    /** Ends the view; the server answers with the local player's own book. */
    public static void close() {
        ClientboundAdminViewPacket.State current = state;
        if (current == null) {
            return;
        }
        state = null;
        Knot.NETWORKING.sendToServer(new ServerboundAdminPacket(current.target(), ServerboundAdminPacket.Action.CLOSE, Optional.empty()));
    }

    /** Forgets the view without telling the server, after leaving it. */
    public static void reset() {
        state = null;
    }
}
