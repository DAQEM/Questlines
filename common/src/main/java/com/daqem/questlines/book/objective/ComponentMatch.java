package com.daqem.questlines.book.objective;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.TypedDataComponent;
import net.minecraft.core.component.predicates.DataComponentPredicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Data components an item must have, for item objectives ({@code components} and {@code predicates} next to
 * {@code item}).
 * <p>
 * {@code components} is a partial match: only the listed component types are checked, and each listed value must be
 * contained in the item's value, compared in their encoded form. Objects match when every listed key matches
 * (so {@code enchantments: {sharpness: 3}} accepts a sword that also has Unbreaking), lists when every listed element
 * matches some element of the item's list, and plain values when they are equal. {@code predicates} takes vanilla
 * item predicate component predicates (the {@code predicates} block of an item predicate), for example level ranges
 * of enchantments.
 */
public final class ComponentMatch {

    public static final ComponentMatch NONE = new ComponentMatch(List.of(), Map.of(), null);

    /** One expected component; {@code exact} holds the decoded value when the expected value was complete. */
    public record Entry(DataComponentType<?> type, JsonElement expected, @Nullable TypedDataComponent<?> exact) {
    }

    private final List<Entry> entries;
    private final Map<DataComponentPredicate.Type<?>, DataComponentPredicate> predicates;
    private final @Nullable DynamicOps<JsonElement> ops;

    private ComponentMatch(List<Entry> entries, Map<DataComponentPredicate.Type<?>, DataComponentPredicate> predicates,
                           @Nullable DynamicOps<JsonElement> ops) {
        this.entries = entries;
        this.predicates = predicates;
        this.ops = ops;
    }

    /**
     * Reads {@code components} and {@code predicates} from an objective. {@code ops} must be registry aware so
     * values that reference registries (enchantments, potions) encode the same way at match time.
     */
    public static ComponentMatch parse(DynamicOps<JsonElement> ops, JsonObject json) {
        if (!json.has("components") && !json.has("predicates")) {
            return NONE;
        }
        List<Entry> entries = new ArrayList<>();
        if (json.has("components")) {
            JsonElement element = json.get("components");
            if (!element.isJsonObject()) {
                throw new JsonParseException("'components' must be an object of component id to value");
            }
            for (Map.Entry<String, JsonElement> component : element.getAsJsonObject().entrySet()) {
                entries.add(entry(ops, component.getKey(), component.getValue()));
            }
        }
        Map<DataComponentPredicate.Type<?>, DataComponentPredicate> predicates = Map.of();
        if (json.has("predicates")) {
            predicates = DataComponentPredicate.CODEC.parse(ops, json.get("predicates"))
                    .getOrThrow(message -> new JsonParseException("Invalid 'predicates': " + message));
        }
        if (entries.isEmpty() && predicates.isEmpty()) {
            return NONE;
        }
        return new ComponentMatch(List.copyOf(entries), Map.copyOf(predicates), ops);
    }

    private static Entry entry(DynamicOps<JsonElement> ops, String rawId, JsonElement expected) {
        Identifier id = Identifier.tryParse(rawId);
        DataComponentType<?> type = id == null ? null : BuiltInRegistries.DATA_COMPONENT_TYPE.getValue(id);
        if (type == null) {
            throw new JsonParseException("Unknown data component '" + rawId + "' in 'components'");
        }
        if (type.isTransient() || type.codec() == null) {
            throw new JsonParseException("Data component '" + rawId + "' in 'components' cannot be matched (it is not saved)");
        }
        TypedDataComponent<?> exact = decode(type, ops, expected);
        if (exact != null) {
            // Normalize what was written ("sharpness" -> "minecraft:sharpness") so it compares with saved values.
            JsonElement canonical = exact.encodeValue(ops).result().orElse(null);
            if (canonical != null) {
                expected = canonical;
            }
        }
        return new Entry(type, expected, exact);
    }

    private static <T> @Nullable TypedDataComponent<T> decode(DataComponentType<T> type, DynamicOps<JsonElement> ops, JsonElement json) {
        DataResult<T> result = type.codecOrThrow().parse(ops, json);
        return result.result().map(value -> new TypedDataComponent<>(type, value)).orElse(null);
    }

    public boolean isEmpty() {
        return entries.isEmpty() && predicates.isEmpty();
    }

    public List<Entry> entries() {
        return entries;
    }

    public boolean test(DataComponentGetter components) {
        for (Entry entry : entries) {
            Object actual = components.get(entry.type());
            if (actual == null) {
                return false;
            }
            if (entry.exact() != null && entry.exact().value().equals(actual)) {
                continue;
            }
            JsonElement encoded = TypedDataComponent.createUnchecked(entry.type(), actual).encodeValue(ops).result().orElse(null);
            if (encoded == null || !contains(entry.expected(), encoded)) {
                return false;
            }
        }
        for (DataComponentPredicate predicate : predicates.values()) {
            if (!predicate.matches(components)) {
                return false;
            }
        }
        return true;
    }

    /** The components that were written in full, for the objective icon. */
    public DataComponentPatch iconPatch() {
        DataComponentPatch.Builder builder = DataComponentPatch.builder();
        for (Entry entry : entries) {
            if (entry.exact() != null) {
                set(builder, entry.exact());
            }
        }
        return builder.build();
    }

    private static <T> void set(DataComponentPatch.Builder builder, TypedDataComponent<T> component) {
        builder.set(component.type(), component.value());
    }

    /** A custom name required by the match, used as the objective's item name. */
    public @Nullable Component customName() {
        for (Entry entry : entries) {
            if (entry.type() == DataComponents.CUSTOM_NAME && entry.exact() != null
                    && entry.exact().value() instanceof Component name) {
                return name;
            }
        }
        return null;
    }

    /**
     * Whether {@code actual} contains {@code expected}: objects by key, lists by element (each expected element
     * matching some actual element), numbers by value and everything else by equality.
     */
    public static boolean contains(JsonElement expected, JsonElement actual) {
        if (expected.isJsonObject()) {
            if (!actual.isJsonObject()) {
                return false;
            }
            JsonObject actualObject = actual.getAsJsonObject();
            for (Map.Entry<String, JsonElement> entry : expected.getAsJsonObject().entrySet()) {
                JsonElement value = actualObject.get(entry.getKey());
                if (value == null || !contains(entry.getValue(), value)) {
                    return false;
                }
            }
            return true;
        }
        if (expected.isJsonArray()) {
            if (!actual.isJsonArray()) {
                return false;
            }
            JsonArray actualArray = actual.getAsJsonArray();
            for (JsonElement wanted : expected.getAsJsonArray()) {
                boolean found = false;
                for (JsonElement candidate : actualArray) {
                    if (contains(wanted, candidate)) {
                        found = true;
                        break;
                    }
                }
                if (!found) {
                    return false;
                }
            }
            return true;
        }
        if (expected.isJsonPrimitive() && actual.isJsonPrimitive()) {
            JsonPrimitive a = expected.getAsJsonPrimitive();
            JsonPrimitive b = actual.getAsJsonPrimitive();
            if (a.isNumber() && b.isNumber()) {
                return a.getAsDouble() == b.getAsDouble();
            }
            if (a.isBoolean() && b.isNumber()) {
                // NBT-backed values (custom_data) store booleans as bytes.
                return (a.getAsBoolean() ? 1 : 0) == b.getAsDouble();
            }
            return a.equals(b);
        }
        return expected.equals(actual);
    }
}
