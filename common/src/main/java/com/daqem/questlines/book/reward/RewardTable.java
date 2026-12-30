package com.daqem.questlines.book.reward;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStackTemplate;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Set;

/**
 * A reusable weighted list of rewards, loaded from {@code reward_tables/<name>.json} or defined inline on a reward.
 */
public record RewardTable(
        Identifier id,
        Component title,
        @Nullable ItemStackTemplate icon,
        boolean hidePreview,
        List<Entry> entries,
        @Nullable CrateDrops crateDrops,
        @Nullable CrateLook crateLook
) {

    public RewardTable(Identifier id, Component title, @Nullable ItemStackTemplate icon, boolean hidePreview, List<Entry> entries) {
        this(id, title, icon, hidePreview, entries, null, null);
    }

    public RewardTable(Identifier id, Component title, @Nullable ItemStackTemplate icon, boolean hidePreview, List<Entry> entries,
                       @Nullable CrateDrops crateDrops) {
        this(id, title, icon, hidePreview, entries, crateDrops, null);
    }

    /**
     * How this table's Reward Crate item looks: {@code crate: {name: "Epic Crate", color: "#FF5500", glow: true}}.
     * {@code name} replaces the item name, {@code color} (RGB) tints the crate's planks and {@code glow} adds the
     * enchantment glint. Without it, crates are plain and named by their lore line (the table title).
     */
    public record CrateLook(@Nullable Component name, @Nullable Integer color, boolean glow) {
    }

    /**
     * Opt-in mob drops of this table's Reward Crate: when a player kills a mob that {@code only} allows (any mob when
     * empty) and {@code exclude} does not, a crate drops with probability {@code chance}.
     */
    public record CrateDrops(float chance, Mobs only, Mobs exclude) {

        /** Mobs in this tag never drop crates unless a table names its own {@code exclude} list. */
        public static final TagKey<EntityType<?>> DEFAULT_EXCLUDE =
                TagKey.create(Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath("questlines", "no_reward_crates"));

        public CrateDrops {
            if (!(chance > 0 && chance <= 1)) {
                throw new IllegalArgumentException("Crate drop 'chance' must be in (0, 1], got " + chance);
            }
        }

        public boolean dropsFrom(EntityType<?> type) {
            return (only.isEmpty() || only.matches(type)) && !exclude.matches(type);
        }
    }

    /** A list of entity types and entity type tags. */
    public record Mobs(List<TagKey<EntityType<?>>> tags, Set<Identifier> entities) {

        public static final Mobs NONE = new Mobs(List.of(), Set.of());

        public Mobs {
            tags = List.copyOf(tags);
            entities = Set.copyOf(entities);
        }

        public boolean isEmpty() {
            return tags.isEmpty() && entities.isEmpty();
        }

        public boolean matches(EntityType<?> type) {
            if (entities.contains(BuiltInRegistries.ENTITY_TYPE.getKey(type))) {
                return true;
            }
            for (TagKey<EntityType<?>> tag : tags) {
                if (type.builtInRegistryHolder().is(tag)) {
                    return true;
                }
            }
            return false;
        }
    }

    public record Entry(Reward reward, double weight) {
        public Entry {
            if (weight <= 0 || !Double.isFinite(weight)) {
                throw new IllegalArgumentException("Reward table entry weight must be positive, got " + weight);
            }
        }
    }

    public double totalWeight() {
        double total = 0;
        for (Entry entry : entries) {
            total += entry.weight();
        }
        return total;
    }

    public float chanceOf(Entry entry) {
        double total = totalWeight();
        return total <= 0 ? 0F : (float) (entry.weight() / total);
    }

    public @Nullable Reward roll(RandomSource random) {
        int index = rollIndex(random);
        return index < 0 ? null : entries.get(index).reward();
    }

    /** Index of a weighted random entry, or {@code -1} when the table is empty. */
    public int rollIndex(RandomSource random) {
        if (entries.isEmpty()) {
            return -1;
        }
        double total = totalWeight();
        if (total <= 0) {
            return 0;
        }
        double pick = random.nextDouble() * total;
        double cumulative = 0;
        for (int i = 0; i < entries.size(); i++) {
            cumulative += entries.get(i).weight();
            if (pick < cumulative) {
                return i;
            }
        }
        return entries.size() - 1;
    }
}
