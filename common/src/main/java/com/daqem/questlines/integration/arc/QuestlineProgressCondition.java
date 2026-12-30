package com.daqem.questlines.integration.arc;

import com.daqem.arc.api.condition.AbstractCondition;
import com.daqem.arc.api.condition.IConditionSerializer;
import com.daqem.arc.api.condition.IConditionType;
import com.daqem.arc.data.ActionData;
import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.engine.QuestEngine;
import com.daqem.questlines.engine.QuestStates;
import com.daqem.questlines.progress.PlayerQuestData;
import com.google.gson.JsonObject;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.GsonHelper;

import java.util.List;

/**
 * Arc condition ({@code questlines:questline_progress}) checking completed quest count or percentage in a questline.
 */
public class QuestlineProgressCondition extends AbstractCondition {

    private final Identifier questlineId;
    private final int minCount;
    private final double minPercent;

    public QuestlineProgressCondition(boolean inverted, Identifier questlineId, int minCount, double minPercent) {
        super(inverted);
        this.questlineId = questlineId;
        this.minCount = minCount;
        this.minPercent = minPercent;
    }

    public Identifier questlineId() {
        return questlineId;
    }

    /** {@code min}: completed quests needed; 0 when not set. */
    public int minCount() {
        return minCount;
    }

    /** {@code min_percent}: share of the questline's quests needed, in percent; 0 when not set. */
    public double minPercent() {
        return minPercent;
    }

    @Override
    public boolean isMet(ActionData actionData) {
        var entity = actionData.getPlayer().arc$getPlayer();
        if (!(entity instanceof ServerPlayer player)) {
            if (entity != null && entity.level().isClientSide()) {
                return QuestlinesArcClientAccess.get().isQuestlineProgressMet(questlineId, minCount, minPercent);
            }
            return false;
        }
        QuestBook book = QuestBook.get();
        List<Quest> quests = book.questsIn(questlineId);
        PlayerQuestData data = QuestEngine.data(player);
        int completed = 0;
        for (Quest quest : quests) {
            if (QuestStates.isCompleted(data, quest.id())) {
                completed++;
            }
        }
        return isMet(completed, quests.size(), QuestStates.isQuestlineCompleted(book, data, questlineId), minCount, minPercent);
    }

    /**
     * The rule shared by the server and the client: with {@code min} or {@code min_percent}, enough of the questline's
     * {@code total} quests are completed; with neither, the questline itself is completed. An empty questline never
     * meets it.
     */
    public static boolean isMet(int completed, int total, boolean questlineCompleted, int minCount, double minPercent) {
        if (total == 0 || (minCount > 0 && completed < minCount)) {
            return false;
        }
        if (minPercent > 0.0) {
            return (completed * 100.0) / total >= minPercent;
        }
        return minCount > 0 || questlineCompleted;
    }

    @Override
    public Component getDescription() {
        var line = QuestBook.get().questline(questlineId);
        Object label = line != null ? line.title() : QuestlinesArcClientAccess.get().questlineTitle(questlineId);
        if (label == null) {
            label = questlineId.toString();
        }
        return getDescription(label, minCount > 0 ? minCount : (int) minPercent + "%");
    }

    @Override
    public IConditionType<?> getType() {
        return QuestlinesArc.QUESTLINE_PROGRESS;
    }

    public static class Serializer implements IConditionSerializer<QuestlineProgressCondition> {
        @Override
        public QuestlineProgressCondition fromJson(Identifier location, JsonObject jsonObject, boolean inverted) {
            Identifier line = Identifier.parse(GsonHelper.getAsString(jsonObject, "questline"));
            int minCount = GsonHelper.getAsInt(jsonObject, "min", 0);
            double minPercent = GsonHelper.getAsDouble(jsonObject, "min_percent", 0.0);
            return new QuestlineProgressCondition(inverted, line, minCount, minPercent);
        }

        @Override
        public QuestlineProgressCondition fromNetwork(Identifier location, RegistryFriendlyByteBuf buf, boolean inverted) {
            return new QuestlineProgressCondition(inverted, buf.readIdentifier(), buf.readVarInt(), buf.readDouble());
        }

        @Override
        public void toNetwork(RegistryFriendlyByteBuf buf, QuestlineProgressCondition type) {
            IConditionSerializer.super.toNetwork(buf, type);
            buf.writeIdentifier(type.questlineId);
            buf.writeVarInt(type.minCount);
            buf.writeDouble(type.minPercent);
        }
    }
}
