package com.daqem.questlines.book.reward;

import com.daqem.knot.Knot;
import com.daqem.questlines.Questlines;
import com.daqem.questlines.network.ClientboundNotifyPacket;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

/**
 * Displays a custom toast notification to the player.
 */
public class ToastReward extends Reward {

    public static final Identifier TYPE = Identifier.fromNamespaceAndPath(Questlines.MOD_ID, "toast");

    private final Component header;
    private final Component message;

    public ToastReward(@Nullable Component title, @Nullable ItemStackTemplate icon,
                       Component header, Component message) {
        super(title, icon);
        this.header = header;
        this.message = message;
    }

    public Component header() {
        return header;
    }

    public Component message() {
        return message;
    }

    @Override
    public Identifier type() {
        return TYPE;
    }

    @Override
    public void grant(ServerPlayer player) {
        if (player.connection == null) {
            return;
        }
        Knot.NETWORKING.sendToPlayer(player, new ClientboundNotifyPacket(
                TYPE,
                ClientboundNotifyPacket.Kind.CUSTOM,
                message,
                Optional.ofNullable(displayIcon()),
                Optional.of(header)));
    }

    @Override
    protected Component describe() {
        return message;
    }

    @Override
    protected @Nullable ItemStackTemplate defaultIcon() {
        return new ItemStackTemplate(Items.BELL);
    }
}
