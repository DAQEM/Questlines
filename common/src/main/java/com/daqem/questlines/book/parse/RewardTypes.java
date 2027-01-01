package com.daqem.questlines.book.parse;

import com.daqem.questlines.api.EditableType;
import com.daqem.questlines.book.ProgressScope;
import com.daqem.arc.api.reward.IRewardType;
import com.daqem.arc.registry.ArcRegistry;
import com.daqem.questlines.book.reward.AdvancementReward;
import com.daqem.questlines.book.reward.ArcReward;
import com.daqem.questlines.book.reward.ChoiceReward;
import com.daqem.questlines.book.reward.CrateReward;
import com.daqem.questlines.book.reward.CommandReward;
import com.daqem.questlines.book.reward.CustomReward;
import com.daqem.questlines.book.reward.EffectReward;
import com.daqem.questlines.book.reward.ItemReward;
import com.daqem.questlines.book.reward.LootTableReward;
import com.daqem.questlines.book.reward.QuestUnlockReward;
import com.daqem.questlines.book.reward.StageReward;
import com.daqem.questlines.book.reward.RandomReward;
import com.daqem.questlines.book.reward.Reward;
import com.daqem.questlines.book.reward.RewardScope;
import com.daqem.questlines.book.reward.RewardTable;
import com.daqem.questlines.book.reward.TableReward;
import com.daqem.questlines.book.reward.ToastReward;
import com.daqem.questlines.book.reward.XpReward;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.ItemStackTemplate;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.SortedMap;

/**
 * Reward types by name, each registered once with its fields and its parser. The fields drive the editor's inspector,
 * the exported schema and the check every reward gets before its parser runs. Other mods register their types through
 * {@link com.daqem.questlines.api.QuestlinesApi#registerRewardType}. A namespaced type that is not registered here is
 * read as an Arc reward.
 */
public final class RewardTypes {

    @FunctionalInterface
    public interface Parser {
        Reward parse(ParseContext context, JsonObject json, @Nullable Component title, @Nullable ItemStackTemplate icon);
    }

    /** Reward types; each also gets the fields every reward has, which {@link #parse} reads. */
    private static final TypeRegistry<Parser> TYPES = new TypeRegistry<>("reward",
            EditableType.of("title icon:item reward_scope:" + EditableType.choices(RewardScope.Kind.values()) + " top:positive"));

    static {
        register("item", EditableType.of("item:item count:positive"), (context, json, title, icon) -> {
            if (!json.has("item")) {
                throw new JsonParseException("Missing 'item'");
            }
            ItemStackTemplate item = context.decode(ItemStackTemplate.CODEC, json.get("item"), "item");
            return new ItemReward(title, icon, item, GsonHelper.getAsInt(json, "count", item.count()));
        });
        register("xp", EditableType.of("amount:int levels:bool"), (context, json, title, icon) -> new XpReward(title, icon,
                GsonHelper.getAsInt(json, "amount"), GsonHelper.getAsBoolean(json, "levels", false)));
        register("effect", EditableType.of("effect duration:int level:positive show_particles:bool"), (context, json, title, icon) -> {
            if (!json.has("effect")) {
                throw new JsonParseException("Missing 'effect'");
            }
            int duration = GsonHelper.getAsInt(json, "duration", 30);
            if (duration <= 0 && duration != EffectReward.INFINITE) {
                throw new JsonParseException("'duration' must be a positive number of seconds, or -1 for infinite");
            }
            int level = GsonHelper.getAsInt(json, "level", 1);
            if (level < 1 || level > 256) {
                throw new JsonParseException("'level' must be between 1 and 256");
            }
            return new EffectReward(title, icon, context.decode(MobEffect.CODEC, json.get("effect"), "effect"),
                    duration, level - 1, GsonHelper.getAsBoolean(json, "show_particles", true));
        });
        register("command", EditableType.of("command"), (context, json, title, icon) -> new CommandReward(title, icon,
                GsonHelper.getAsString(json, "command")));
        register("advancement", EditableType.of("advancement/~id criterion"), (context, json, title, icon) -> {
            String criterion = json.has("criterion") ? GsonHelper.getAsString(json, "criterion") : null;
            return new AdvancementReward(title, icon, Identifier.parse(GsonHelper.getAsString(json, "advancement")), criterion);
        });
        register("toast", EditableType.of("header/toast_title message/subtitle"), (context, json, title, icon) -> {
            Component header = Objects.requireNonNullElseGet(context.optionalText(json, "header"),
                    () -> Component.translatable("questlines.toast.custom"));
            Component message = context.optionalText(json, "message");
            return new ToastReward(title, icon, header, message != null ? message : title != null ? title : header);
        });
        register("quest_unlock", EditableType.of("quest:quest complete:bool"), (context, json, title, icon) -> new QuestUnlockReward(title, icon,
                BookParser.resolveReference(context.quest(), GsonHelper.getAsString(json, "quest")),
                GsonHelper.getAsBoolean(json, "complete", false)));
        register("stage", EditableType.of("stage remove:bool scope:" + EditableType.choices(ProgressScope.values())),
                (context, json, title, icon) -> new StageReward(title, icon, ObjectiveTypes.stageName(json),
                        GsonHelper.getAsBoolean(json, "remove", false), stageScope(context, json)));
        register("custom", EditableType.of("id data"), (context, json, title, icon) -> {
            Identifier rewardId = json.has("id")
                    ? Identifier.parse(GsonHelper.getAsString(json, "id"))
                    : context.quest();
            JsonObject data = json.has("data") ? GsonHelper.getAsJsonObject(json, "data") : new JsonObject();
            return new CustomReward(title, icon, rewardId, data);
        });
        register("arc", EditableType.of("reward:arc_reward"), (context, json, title, icon) -> {
            JsonObject rewardJson = json.has("reward") ? GsonHelper.getAsJsonObject(json, "reward") : json;
            return parseArcReward(context, rewardJson, title, icon);
        });
        register("loot_table", EditableType.of("loot_table/table rolls:positive"), (context, json, title, icon) -> {
            if (!json.has("loot_table")) {
                throw new JsonParseException("Missing 'loot_table'");
            }
            Identifier lootTable = Identifier.parse(GsonHelper.getAsString(json, "loot_table"));
            int rolls = GsonHelper.getAsInt(json, "rolls", 1);
            if (rolls < 1) {
                throw new JsonParseException("'rolls' must be at least 1");
            }
            return new LootTableReward(title, icon, lootTable, rolls);
        });
        register("table", EditableType.of("table hide_preview:bool"), (context, json, title, icon) -> {
            if (!json.has("table")) {
                throw new JsonParseException("Missing 'table'");
            }
            RewardTable table = context.rewardTable(GsonHelper.getAsString(json, "table"));
            boolean hidePreview = GsonHelper.getAsBoolean(json, "hide_preview", false);
            return new TableReward(title, icon, table, hidePreview);
        });
        register("crate", EditableType.of("table count:positive"), (context, json, title, icon) -> {
            if (!json.has("table")) {
                throw new JsonParseException("Missing 'table'");
            }
            int count = GsonHelper.getAsInt(json, "count", 1);
            if (count < 1) {
                throw new JsonParseException("'count' must be at least 1");
            }
            return new CrateReward(title, icon, context.rewardTable(GsonHelper.getAsString(json, "table")), count);
        });
        register("random", EditableType.of("table rolls:positive hide_preview:bool rewards/entries:list"), (context, json, title, icon) -> {
            int rolls = GsonHelper.getAsInt(json, "rolls", 1);
            if (rolls < 1) {
                throw new JsonParseException("'rolls' must be at least 1");
            }
            boolean hidePreview = GsonHelper.getAsBoolean(json, "hide_preview", false);
            RewardTable table;
            if (json.has("table")) {
                table = context.rewardTable(GsonHelper.getAsString(json, "table"));
            } else {
                List<RewardTable.Entry> entries = parseTableEntries(context, json, nestedKeyBase("entry"));
                if (entries.isEmpty()) {
                    throw new JsonParseException("Random reward must specify 'table' or non-empty 'rewards'");
                }
                Component tableTitle = title != null ? title : Component.literal("Random");
                table = new RewardTable(context.quest(), tableTitle, icon, hidePreview, entries);
            }
            return new RandomReward(title, icon, table, rolls, hidePreview);
        });
        register("choice", EditableType.of("table rewards/options:list"), (context, json, title, icon) -> {
            List<Reward> options = new ArrayList<>();
            if (json.has("table")) {
                RewardTable table = context.rewardTable(GsonHelper.getAsString(json, "table"));
                for (RewardTable.Entry entry : table.entries()) {
                    if (entry.reward() instanceof ChoiceReward) {
                        throw new JsonParseException("Choice rewards cannot be nested inside another choice reward");
                    }
                    options.add(entry.reward());
                }
            } else {
                if (!json.has("rewards")) {
                    throw new JsonParseException("Choice reward must specify 'table', 'rewards' or 'options'");
                }
                JsonArray array = GsonHelper.getAsJsonArray(json, "rewards");
                for (int i = 0; i < array.size(); i++) {
                    JsonObject optionJson = GsonHelper.convertToJsonObject(array.get(i), "choice option");
                    Reward option = parse(context.at("rewards[" + i + "]"), optionJson, nestedKey("option", i));
                    if (option instanceof ChoiceReward) {
                        throw new JsonParseException("Choice rewards cannot be nested inside another choice reward");
                    }
                    options.add(option);
                }
            }
            if (options.isEmpty()) {
                throw new JsonParseException("Choice reward must have at least one option");
            }
            return new ChoiceReward(title, icon, options);
        });
    }

    /** The derived lang key of the reward being parsed, for the keys of nested rewards (choice options, entries). */
    private static final ThreadLocal<String> KEY = new ThreadLocal<>();

    private RewardTypes() {
    }

    /**
     * Registers a reward type with its own fields, see {@link TypeRegistry#register}. Names without a namespace
     * belong to Questlines; other mods use {@code modid:name}.
     */
    public static void register(String name, EditableType fields, Parser parser) {
        TYPES.register(name, fields, parser);
    }

    public static @Nullable TypeRegistry.Type<Parser> get(String name) {
        return TYPES.get(name);
    }

    /** The fields of every reward type, by name. */
    public static SortedMap<String, EditableType> types() {
        return TYPES.fields();
    }

    /**
     * {@code scope} of a {@code stage} reward. The older {@code server: true} still means {@code scope: server}, with a
     * warning.
     */
    private static ProgressScope stageScope(ParseContext context, JsonObject json) {
        if (json.has("scope")) {
            return ProgressScope.parse(GsonHelper.getAsString(json, "scope"));
        }
        if (json.has("server")) {
            context.warn("server", "'server' is deprecated, use 'scope: server'");
            return GsonHelper.getAsBoolean(json, "server") ? ProgressScope.SERVER : ProgressScope.PLAYER;
        }
        return ProgressScope.PLAYER;
    }

    public static Reward parse(ParseContext context, JsonObject json) {
        return parse(context, json, null);
    }

    /**
     * Parses a reward. With a {@code key} (see {@link BookParser#rewardKey}), the title is translatable as
     * {@code <key>.title} when a book lang file has that key, and nested rewards get keys below it.
     */
    public static Reward parse(ParseContext context, JsonObject json, @Nullable String key) {
        String rawType = GsonHelper.getAsString(json, "type").toLowerCase(Locale.ROOT);
        String type = rawType.startsWith("questlines:") ? rawType.substring("questlines:".length()) : rawType;
        TypeRegistry.Type<Parser> rewardType = get(type);
        if (rewardType == null) {
            if (rawType.contains(":")) {
                Identifier id = Identifier.parse(rawType);
                if (ArcRegistry.REWARD.containsKey(id)) {
                    return parseArcReward(context, json, title(context, json, key), context.optionalIcon(json, "icon"))
                            .withScope(RewardScope.parse(json));
                }
            }
            throw new JsonParseException("Unknown reward type '" + type + "'");
        }
        JsonObject fields = context.read(rewardType.fields(), json, type);
        String outer = KEY.get();
        KEY.set(key);
        try {
            return rewardType.parser().parse(context, fields, title(context, fields, key), context.optionalIcon(fields, "icon"))
                    .withScope(RewardScope.parse(fields));
        } finally {
            KEY.set(outer);
        }
    }

    /** The key base of the entries of the reward being parsed ({@code <key>.entry}), or null without a key. */
    private static @Nullable String nestedKeyBase(String kind) {
        String key = KEY.get();
        return key == null ? null : key + "." + kind;
    }

    /** The derived key of a nested reward of the reward being parsed, or null when that reward has no key. */
    private static @Nullable String nestedKey(String kind, int index) {
        String key = KEY.get();
        return key == null ? null : key + "." + kind + "." + index;
    }

    private static @Nullable Component title(ParseContext context, JsonObject json, @Nullable String key) {
        return key == null ? context.optionalText(json, "title") : context.translatableText(json, "title", key + ".title");
    }

    private static ArcReward parseArcReward(ParseContext context, JsonObject rewardJson,
                                            @Nullable Component title, @Nullable ItemStackTemplate icon) {
        Identifier arcTypeId = Identifier.parse(GsonHelper.getAsString(rewardJson, "type"));
        IRewardType<?> arcType = ArcRegistry.REWARD.getOptional(arcTypeId)
                .orElseThrow(() -> new JsonParseException("Unknown Arc reward '" + arcTypeId + "'"));
        try {
            return new ArcReward(title, icon, arcType.getSerializer().fromJson(context.quest(), rewardJson));
        } catch (RuntimeException e) {
            throw new JsonParseException("Invalid Arc reward '" + arcTypeId + "': " + e.getMessage(), e);
        }
    }

    public static List<RewardTable.Entry> parseTableEntries(ParseContext context, JsonObject json) {
        return parseTableEntries(context, json, null);
    }

    /**
     * Parses the {@code rewards} of a reward table or random reward, read with its fields (so {@code entries} is read
     * as {@code rewards}). With a {@code keyBase}, entry {@code i} gets the derived key {@code <keyBase>.<i>}, so its
     * title is {@code <keyBase>.<i>.title}.
     */
    public static List<RewardTable.Entry> parseTableEntries(ParseContext context, JsonObject json, @Nullable String keyBase) {
        if (!json.has("rewards")) {
            return List.of();
        }
        JsonArray array = GsonHelper.getAsJsonArray(json, "rewards");
        List<RewardTable.Entry> entries = new ArrayList<>();
        for (int i = 0; i < array.size(); i++) {
            JsonObject obj = GsonHelper.convertToJsonObject(array.get(i), "reward entry");
            double weight = obj.has("weight") ? obj.get("weight").getAsDouble() : 1.0;
            if (weight <= 0 || !Double.isFinite(weight)) {
                throw new JsonParseException("Reward entry 'weight' must be positive, got " + weight);
            }
            JsonObject rewardJson = obj.has("reward") ? GsonHelper.getAsJsonObject(obj, "reward") : obj;
            Reward reward = parse(context.at("rewards[" + i + "]" + (obj.has("reward") ? ".reward" : "")), rewardJson,
                    keyBase == null ? null : keyBase + "." + i);
            if (reward instanceof ChoiceReward) {
                throw new JsonParseException("Reward tables cannot contain choice rewards");
            }
            entries.add(new RewardTable.Entry(reward, weight));
        }
        return List.copyOf(entries);
    }
}
