package com.daqem.questlines.book.reward;

import com.daqem.questlines.Questlines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

/**
 * Grants every entry of a {@link RewardTable}.
 */
public class TableReward extends Reward {

    public static final Identifier TYPE = Identifier.fromNamespaceAndPath(Questlines.MOD_ID, "table");

    private final RewardTable table;
    private final boolean hidePreview;

    public TableReward(@Nullable Component title, @Nullable ItemStackTemplate icon, RewardTable table, boolean hidePreview) {
        super(title, icon);
        this.table = table;
        this.hidePreview = hidePreview || table.hidePreview();
    }

    public RewardTable table() {
        return table;
    }

    public boolean hidePreview() {
        return hidePreview;
    }

    @Override
    public Identifier type() {
        return TYPE;
    }

    @Override
    public void grant(ServerPlayer player) {
        for (RewardTable.Entry entry : table.entries()) {
            entry.reward().grant(player);
        }
    }

    @Override
    protected Component describe() {
        return table.title();
    }

    @Override
    protected @Nullable ItemStackTemplate defaultIcon() {
        return table.icon() != null ? table.icon() : new ItemStackTemplate(Items.BUNDLE);
    }
}
