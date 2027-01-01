package com.daqem.questlines.integration.arc;

import com.daqem.arc.api.action.holder.AbstractActionHolder;
import com.daqem.arc.api.action.holder.IActionHolderSerializer;
import com.daqem.arc.api.action.holder.IActionHolderType;
import com.google.gson.JsonObject;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;

/**
 * Per-player Arc action holder that contains the actions of every objective the player is currently working on.
 * It is rebuilt whenever the set of active objectives changes, so completed and locked quests cost nothing.
 */
public class ObjectivesHolder extends AbstractActionHolder {

    public ObjectivesHolder() {
        this(QuestlinesArc.HOLDER_ID);
    }

    public ObjectivesHolder(Identifier location) {
        super(location);
    }

    @Override
    public IActionHolderType<?> getType() {
        return QuestlinesArc.OBJECTIVES_HOLDER;
    }

    public static class Serializer implements IActionHolderSerializer<ObjectivesHolder> {

        @Override
        public ObjectivesHolder fromJson(JsonObject jsonObject, Identifier location) {
            return new ObjectivesHolder(location);
        }

        @Override
        public ObjectivesHolder fromNetwork(RegistryFriendlyByteBuf friendlyByteBuf, Identifier location) {
            return new ObjectivesHolder(location);
        }
    }
}
