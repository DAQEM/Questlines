package com.daqem.questlines.book.objective;

import com.daqem.questlines.Questlines;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.parse.ParseContext;
import com.daqem.questlines.progress.PlayerQuestData;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stat;
import net.minecraft.stats.StatType;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.Set;

/**
 * State objective tracking a vanilla player statistic (defaults to {@code minecraft:custom}).
 */
public class StatObjective extends Objective {

    public static final Identifier TYPE = Identifier.fromNamespaceAndPath(Questlines.MOD_ID, "stat");

    private final Identifier statTypeId;
    private final Identifier statId;

    public StatObjective(ObjectiveProperties properties, Identifier statTypeId, Identifier statId) {
        super(properties);
        this.statTypeId = statTypeId;
        this.statId = statId;
    }

    @Override
    public Identifier type() {
        return TYPE;
    }

    @Override
    public Set<StateTrigger> triggers() {
        return EnumSet.of(StateTrigger.STAT);
    }

    @Override
    public ObjectiveKind kind() {
        return ObjectiveKind.STATE;
    }

    @Override
    public int evaluate(ServerPlayer player, QuestBook book, PlayerQuestData data) {
        StatType<?> type = BuiltInRegistries.STAT_TYPE.getValue(statTypeId);
        if (type == null) {
            return 0;
        }
        Stat<?> stat = resolveStat(type, statId);
        if (stat == null) {
            return 0;
        }
        return Math.min(count, Math.max(0, player.getStats().getValue(stat)));
    }

    private static <T> @Nullable Stat<T> resolveStat(StatType<T> type, Identifier id) {
        return type.getRegistry().getOptional(id).map(type::get).orElse(null);
    }

    @Override
    protected Component describe() {
        Component name = Component.translatableWithFallback(
                "stat." + statId.getNamespace() + "." + statId.getPath().replace('/', '.'),
                ParseContext.prettify(statId.getPath()));
        return Questlines.API.translatable("objective.stat", name, count);
    }

    @Override
    protected @Nullable ItemStackTemplate defaultIcon() {
        return new ItemStackTemplate(Items.SPYGLASS);
    }
}
