package com.daqem.questlines.book.reward;

import com.daqem.questlines.Questlines;
import com.daqem.questlines.book.ProgressScope;
import com.daqem.questlines.engine.Stages;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

/**
 * {@code stage}: adds (or with {@code remove: true} removes) a stage for the player, the player's team
 * ({@code scope: team}) or the whole server ({@code scope: server}).
 */
public class StageReward extends Reward {

    public static final Identifier TYPE = Identifier.fromNamespaceAndPath(Questlines.MOD_ID, "stage");

    private final String stage;
    private final boolean remove;
    private final ProgressScope scope;

    public StageReward(@Nullable Component title, @Nullable ItemStackTemplate icon, String stage, boolean remove, ProgressScope scope) {
        super(title, icon);
        this.stage = stage;
        this.remove = remove;
        this.scope = scope;
    }

    /** Who holds the stage. */
    public ProgressScope stageScope() {
        return scope;
    }

    public String stage() {
        return stage;
    }

    public boolean remove() {
        return remove;
    }

    @Override
    public Identifier type() {
        return TYPE;
    }

    @Override
    public void grant(ServerPlayer player) {
        switch (scope) {
            case SERVER -> Stages.setServer(player.level().getServer(), stage, !remove);
            case TEAM -> Stages.setTeam(player, stage, !remove);
            case PLAYER -> Stages.set(player, stage, !remove);
        }
    }

    @Override
    protected Component describe() {
        return Questlines.API.translatable(remove ? "reward.stage_remove"
                : scope == ProgressScope.SERVER ? "reward.stage_server"
                : scope == ProgressScope.TEAM ? "reward.stage_team" : "reward.stage", stage);
    }

    @Override
    protected @Nullable ItemStackTemplate defaultIcon() {
        return new ItemStackTemplate(Items.END_CRYSTAL);
    }
}
