package com.daqem.questlines.importer.ftb;

import com.daqem.questlines.importer.ImportReport;
import com.daqem.questlines.importer.ImportValidator;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import org.jetbrains.annotations.Nullable;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads FTB item NBT: plain items, item filters (FTB Filter System and the older Item Filters mod), loot crate items
 * and icons, and writes them the way Questlines does.
 */
final class FtbItems {

    private static final Pattern FILTER_TAG = Pattern.compile("item_tag\\(([a-z0-9_.-]+:[a-z0-9_./-]+)\\)");
    private static final Pattern FILTER_ITEM = Pattern.compile("item\\(([a-z0-9_.-]+:[a-z0-9_./-]+)\\)");

    private final ImportValidator validator;
    private final ImportReport report;

    /** An item from FTB NBT: an id (or {@code #tag}), count and data components, or why it cannot be used. */
    record ItemStack(String id, int count, @Nullable JsonObject components, boolean legacyTag, @Nullable String error) {
        static ItemStack error(String error) {
            return new ItemStack("", 0, null, false, error);
        }
    }

    FtbItems(ImportValidator validator, ImportReport report) {
        this.validator = validator;
        this.report = report;
    }

    static ItemStack stack(@Nullable JsonElement raw) {
        if (raw == null) {
            return ItemStack.error("No item");
        }
        if (raw.isJsonPrimitive()) {
            String id = raw.getAsString();
            return id.isEmpty() ? ItemStack.error("No item") : new ItemStack(id, 1, null, false, null);
        }
        if (!raw.isJsonObject()) {
            return ItemStack.error("Unreadable item " + raw);
        }
        JsonObject nbt = raw.getAsJsonObject();
        String id = Nbt.str(nbt, "id");
        if (id.isEmpty() || id.equals("minecraft:air")) {
            return ItemStack.error("No item");
        }
        int count = Math.max(1, Nbt.integer(nbt, nbt.has("count") ? "count" : "Count", 1));
        JsonObject components = nbt.has("components") && nbt.get("components").isJsonObject() ? nbt.getAsJsonObject("components") : null;
        if (id.startsWith("itemfilters:") || id.startsWith("ftbfiltersystem:")) {
            return filter(id, nbt, components, count);
        }
        return new ItemStack(id, count, components, nbt.has("tag"), null);
    }

    /** Item filters that name a single item or tag become that item or tag; others cannot be imported. */
    private static ItemStack filter(String id, JsonObject nbt, @Nullable JsonObject components, int count) {
        if (id.equals("ftbfiltersystem:smart_filter")) {
            String filter = components == null ? "" : Nbt.str(components, "ftbfiltersystem:filter");
            Matcher tag = FILTER_TAG.matcher(filter);
            if (tag.matches()) {
                return new ItemStack("#" + tag.group(1), count, null, false, null);
            }
            Matcher item = FILTER_ITEM.matcher(filter);
            if (item.matches()) {
                return new ItemStack(item.group(1), count, null, false, null);
            }
            return ItemStack.error("Smart filter '" + filter + "' is not a single item or tag");
        }
        if (id.equals("itemfilters:tag")) {
            String tag = Nbt.str(Nbt.compound(nbt, "tag"), "value");
            return tag.isEmpty() ? ItemStack.error("Item filter without a tag") : new ItemStack("#" + tag, count, null, false, null);
        }
        return ItemStack.error("Item filter " + id + " cannot be imported");
    }

    /** An item as Questlines writes it: a plain id, or {@code {id, count, components}}. */
    static JsonElement json(ItemStack item, boolean withCount) {
        if ((!withCount || item.count() == 1) && (item.components() == null || item.components().isEmpty())) {
            return new JsonPrimitive(item.id());
        }
        JsonObject json = new JsonObject();
        json.addProperty("id", item.id());
        if (withCount && item.count() != 1) {
            json.addProperty("count", item.count());
        }
        if (item.components() != null && !item.components().isEmpty()) {
            json.add("components", item.components());
        }
        return json;
    }

    /** The id of an item or fluid stack: a plain string, or the {@code id} of a compound. */
    static String stackId(@Nullable JsonElement stack) {
        return stack == null ? "" : stack.isJsonPrimitive() ? stack.getAsString()
                : stack.isJsonObject() ? Nbt.str(stack.getAsJsonObject(), "id") : "";
    }

    /** Whether an FTB item is a loot crate ({@code ftbquests:lootcrate}). */
    static boolean isCrate(@Nullable JsonElement item) {
        return stackId(item).equals("ftbquests:lootcrate");
    }

    /** The crate string id of a loot crate item: a data component since 1.20.5, an NBT tag before. */
    static String crateId(JsonElement item) {
        if (!item.isJsonObject()) {
            return "";
        }
        JsonObject nbt = item.getAsJsonObject();
        String id = Nbt.str(Nbt.compound(nbt, "components"), "ftbquests:loot_crate");
        return id.isEmpty() ? Nbt.str(Nbt.compound(nbt, "tag"), "type") : id;
    }

    /** The {@code icon} of an FTB object as a validated Questlines item, or null when it has none that works. */
    @Nullable JsonElement icon(JsonObject nbt, String source, String target) {
        if (!nbt.has("icon")) {
            return null;
        }
        ItemStack item = stack(nbt.get("icon"));
        if (item.error() != null || item.id().startsWith("#")) {
            report.unmapped(source, target, "icon", item.error() != null ? item.error() : "Tag icons are not supported");
            return null;
        }
        JsonElement json = json(item, false);
        String error = validator.item(json);
        if (error != null && json.isJsonObject()) {
            // Retry without components: an unknown component should not cost the whole icon.
            JsonElement plain = new JsonPrimitive(item.id());
            if (validator.item(plain) == null) {
                report.approximated(source, target, "icon", "Item components dropped: " + error);
                return plain;
            }
        }
        if (error != null) {
            report.unmapped(source, target, "icon", error);
            return null;
        }
        if (item.legacyTag()) {
            report.approximated(source, target, "icon", "Pre-1.20.5 item NBT dropped");
        }
        return json;
    }
}
