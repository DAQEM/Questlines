package com.daqem.questlines.integration.arc;

import com.daqem.arc.api.condition.AbstractCondition;
import com.daqem.arc.api.condition.IConditionSerializer;
import com.daqem.arc.data.ActionData;
import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.google.gson.JsonObject;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.GsonHelper;

/**
 * An Arc condition about the state of one quest. On the server it reads the player's progress; on a client, which
 * evaluates conditions for tooltips, it asks the client's quest data through {@link QuestlinesArcClientAccess}.
 */
public abstract class QuestCondition extends AbstractCondition {

    private final Identifier questId;

    protected QuestCondition(boolean inverted, Identifier questId) {
        super(inverted);
        this.questId = questId;
    }

    public Identifier questId() {
        return questId;
    }

    @Override
    public boolean isMet(ActionData actionData) {
        var entity = actionData.getPlayer().arc$getPlayer();
        if (entity instanceof ServerPlayer player) {
            return isMetOnServer(player);
        }
        if (entity != null && entity.level().isClientSide()) {
            return isMetOnClient();
        }
        return false;
    }

    /** Whether the quest is in the state this condition checks for, for a player on the server. */
    protected abstract boolean isMetOnServer(ServerPlayer player);

    /** Whether the quest is in the state this condition checks for, from the client's quest data. */
    protected abstract boolean isMetOnClient();

    /** The description with the quest's title: from the book on the server, from the client's data otherwise. */
    @Override
    public Component getDescription() {
        Quest quest = QuestBook.get().quest(questId);
        if (quest != null) {
            return getDescription(quest.title());
        }
        Component clientTitle = QuestlinesArcClientAccess.get().questTitle(questId);
        return getDescription(clientTitle != null ? clientTitle : questId.toString());
    }

    /** Makes a condition from its {@code inverted} flag and quest id. */
    @FunctionalInterface
    protected interface Factory<T extends QuestCondition> {
        T create(boolean inverted, Identifier questId);
    }

    /** Reads a quest condition from {@code "quest"} in JSON and writes the quest id on the network. */
    protected static class QuestSerializer<T extends QuestCondition> implements IConditionSerializer<T> {

        private final Factory<T> factory;

        protected QuestSerializer(Factory<T> factory) {
            this.factory = factory;
        }

        @Override
        public T fromJson(Identifier location, JsonObject jsonObject, boolean inverted) {
            return factory.create(inverted, Identifier.parse(GsonHelper.getAsString(jsonObject, "quest")));
        }

        @Override
        public T fromNetwork(Identifier location, RegistryFriendlyByteBuf buf, boolean inverted) {
            return factory.create(inverted, buf.readIdentifier());
        }

        @Override
        public void toNetwork(RegistryFriendlyByteBuf buf, T type) {
            IConditionSerializer.super.toNetwork(buf, type);
            buf.writeIdentifier(type.questId());
        }
    }
}
