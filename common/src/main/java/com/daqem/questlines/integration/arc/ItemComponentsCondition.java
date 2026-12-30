package com.daqem.questlines.integration.arc;

import com.daqem.arc.api.action.data.IActionDataType;
import com.daqem.arc.api.condition.AbstractCondition;
import com.daqem.arc.api.condition.IConditionSerializer;
import com.daqem.arc.api.condition.IConditionType;
import com.daqem.arc.data.ActionData;
import com.daqem.arc.data.RegistryOpsContext;
import com.daqem.questlines.book.objective.ComponentMatch;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;

import java.util.Set;

/**
 * Arc condition ({@code questlines:item_components}) that checks the action's item against {@code components} and
 * {@code predicates}, with the partial matching of {@link ComponentMatch}. Event objectives with item targets add it
 * when their objective lists components.
 */
public class ItemComponentsCondition extends AbstractCondition {

    private final JsonObject json;
    private final ComponentMatch match;

    public ItemComponentsCondition(boolean inverted, JsonObject json, ComponentMatch match) {
        super(inverted);
        this.json = json;
        this.match = match;
    }

    @Override
    public boolean isMet(ActionData actionData) {
        ItemStack stack = actionData.getData(IActionDataType.ITEM_STACK);
        return stack != null && !stack.isEmpty() && match.test(stack);
    }

    @Override
    public Component getDescription() {
        return getDescription(String.join(", ", json.has("components") ? json.getAsJsonObject("components").keySet() : Set.of()));
    }

    @Override
    public IConditionType<?> getType() {
        return QuestlinesArc.ITEM_COMPONENTS;
    }

    /** Only {@code components} and {@code predicates} of an objective, for the condition JSON. */
    public static JsonObject json(JsonObject objective) {
        JsonObject condition = new JsonObject();
        condition.addProperty("type", QuestlinesArc.ITEM_COMPONENTS_ID.toString());
        if (objective.has("components")) {
            condition.add("components", objective.get("components").deepCopy());
        }
        if (objective.has("predicates")) {
            condition.add("predicates", objective.get("predicates").deepCopy());
        }
        return condition;
    }

    public static class Serializer implements IConditionSerializer<ItemComponentsCondition> {
        @Override
        public ItemComponentsCondition fromJson(Identifier location, JsonObject jsonObject, boolean inverted) {
            return new ItemComponentsCondition(inverted, jsonObject,
                    ComponentMatch.parse(RegistryOpsContext.getOps(JsonOps.INSTANCE), jsonObject));
        }

        @Override
        public ItemComponentsCondition fromNetwork(Identifier location, RegistryFriendlyByteBuf buf, boolean inverted) {
            JsonObject json = JsonParser.parseString(buf.readUtf()).getAsJsonObject();
            return new ItemComponentsCondition(inverted, json,
                    ComponentMatch.parse(RegistryOps.create(JsonOps.INSTANCE, buf.registries()), json));
        }

        @Override
        public void toNetwork(RegistryFriendlyByteBuf buf, ItemComponentsCondition type) {
            IConditionSerializer.super.toNetwork(buf, type);
            buf.writeUtf(type.json.toString());
        }
    }
}
