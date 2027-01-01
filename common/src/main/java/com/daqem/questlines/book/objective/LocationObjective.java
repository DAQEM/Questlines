package com.daqem.questlines.book.objective;

import com.daqem.questlines.Questlines;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.Waypoint;
import com.daqem.questlines.book.parse.ParseContext;
import com.daqem.questlines.progress.PlayerQuestData;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Location-based state objectives: {@code in_dimension}, {@code in_biome}, {@code in_structure} and {@code in_area}.
 */
public abstract class LocationObjective extends Objective {

    protected LocationObjective(ObjectiveProperties properties) {
        super(properties);
    }

    @Override
    public Set<StateTrigger> triggers() {
        return EnumSet.of(StateTrigger.LOCATION);
    }

    @Override
    public ObjectiveKind kind() {
        return ObjectiveKind.STATE;
    }

    /** The icon for a dimension: a block it is made of for the vanilla ones, a compass for others. */
    public static ItemStackTemplate dimensionIcon(Identifier dimension) {
        return switch (dimension.toString()) {
            case "minecraft:the_nether" -> new ItemStackTemplate(Items.OBSIDIAN);
            case "minecraft:the_end" -> new ItemStackTemplate(Items.END_STONE);
            case "minecraft:overworld" -> new ItemStackTemplate(Items.GRASS_BLOCK);
            default -> new ItemStackTemplate(Items.COMPASS);
        };
    }

    public static final class InDimension extends LocationObjective {
        public static final Identifier TYPE = Identifier.fromNamespaceAndPath(Questlines.MOD_ID, "in_dimension");
        private final Identifier dimension;

        public InDimension(ObjectiveProperties properties, Identifier dimension) {
            super(properties);
            this.dimension = dimension;
        }

        @Override
        public Identifier type() {
            return TYPE;
        }

        @Override
        public int evaluate(ServerPlayer player, QuestBook book, PlayerQuestData data) {
            return player.level().dimension().identifier().equals(dimension) ? count : 0;
        }

        @Override
        protected Component describe() {
            return Questlines.API.translatable("objective.in_dimension", DisplayNames.dimension(dimension));
        }

        @Override
        protected @Nullable ItemStackTemplate defaultIcon() {
            return dimensionIcon(dimension);
        }
    }

    public static final class InBiome extends LocationObjective {
        public static final Identifier TYPE = Identifier.fromNamespaceAndPath(Questlines.MOD_ID, "in_biome");
        private final Identifier target;
        private final boolean isTag;

        public InBiome(ObjectiveProperties properties, Identifier target, boolean isTag) {
            super(properties);
            this.target = target;
            this.isTag = isTag;
        }

        @Override
        public Identifier type() {
            return TYPE;
        }

        @Override
        public int evaluate(ServerPlayer player, QuestBook book, PlayerQuestData data) {
            Holder<Biome> biome = player.level().getBiome(player.blockPosition());
            boolean match = isTag
                    ? biome.is(TagKey.create(Registries.BIOME, target))
                    : biome.is(ResourceKey.create(Registries.BIOME, target));
            return match ? count : 0;
        }

        @Override
        protected Component describe() {
            Component name = isTag
                    ? TagNames.name(Registries.BIOME, target)
                    : Component.translatableWithFallback(
                            "biome." + target.getNamespace() + "." + target.getPath().replace('/', '.'),
                            ParseContext.prettify(target.getPath()));
            return Questlines.API.translatable("objective.in_biome", name);
        }

        @Override
        protected @Nullable ItemStackTemplate defaultIcon() {
            return new ItemStackTemplate(Items.FILLED_MAP);
        }
    }

    public static final class InStructure extends LocationObjective {
        public static final Identifier TYPE = Identifier.fromNamespaceAndPath(Questlines.MOD_ID, "in_structure");
        private final Identifier target;
        private final boolean isTag;

        public InStructure(ObjectiveProperties properties, Identifier target, boolean isTag) {
            super(properties);
            this.target = target;
            this.isTag = isTag;
        }

        @Override
        public Identifier type() {
            return TYPE;
        }

        @Override
        public int evaluate(ServerPlayer player, QuestBook book, PlayerQuestData data) {
            Predicate<Holder<Structure>> predicate = isTag
                    ? holder -> holder.is(TagKey.create(Registries.STRUCTURE, target))
                    : holder -> holder.is(ResourceKey.create(Registries.STRUCTURE, target));
            return player.level().structureManager().getStructureWithPieceAt(player.blockPosition(), predicate) != null ? count : 0;
        }

        @Override
        protected Component describe() {
            Component name = isTag
                    ? TagNames.name(Registries.STRUCTURE, target)
                    : Component.literal(ParseContext.prettify(target.getPath()));
            return Questlines.API.translatable("objective.in_structure", name);
        }

        @Override
        protected @Nullable ItemStackTemplate defaultIcon() {
            return new ItemStackTemplate(Items.COMPASS);
        }
    }

    public static final class InArea extends LocationObjective {
        /** Areas change with every block moved, which no event reports. */
        @Override
        public Set<StateTrigger> triggers() {
            return EnumSet.of(StateTrigger.POLL);
        }

        public static final Identifier TYPE = Identifier.fromNamespaceAndPath(Questlines.MOD_ID, "in_area");
        private final @Nullable Identifier dimension;
        private final double x1;
        private final double y1;
        private final double z1;
        private final double x2;
        private final double y2;
        private final double z2;
        private final double radius;

        public static InArea box(ObjectiveProperties properties, @Nullable Identifier dimension,
                                 double x1, double y1, double z1, double x2, double y2, double z2) {
            return new InArea(properties, dimension, Math.min(x1, x2), Math.min(y1, y2), Math.min(z1, z2),
                    Math.max(x1, x2), Math.max(y1, y2), Math.max(z1, z2), -1);
        }

        public static InArea sphere(ObjectiveProperties properties, @Nullable Identifier dimension,
                                    double cx, double cy, double cz, double radius) {
            return new InArea(properties, dimension, cx, cy, cz, cx, cy, cz, Math.max(0, radius));
        }

        private InArea(ObjectiveProperties properties, @Nullable Identifier dimension,
                       double x1, double y1, double z1, double x2, double y2, double z2, double radius) {
            super(properties);
            this.dimension = dimension;
            this.x1 = x1;
            this.y1 = y1;
            this.z1 = z1;
            this.x2 = x2;
            this.y2 = y2;
            this.z2 = z2;
            this.radius = radius;
        }

        @Override
        public Identifier type() {
            return TYPE;
        }

        @Override
        public int evaluate(ServerPlayer player, QuestBook book, PlayerQuestData data) {
            if (dimension != null && !player.level().dimension().identifier().equals(dimension)) {
                return 0;
            }
            return contains(player.position()) ? count : 0;
        }

        public boolean contains(Vec3 pos) {
            if (radius >= 0) {
                double dx = pos.x - x1;
                double dy = pos.y - y1;
                double dz = pos.z - z1;
                return dx * dx + dy * dy + dz * dz <= radius * radius;
            }
            return pos.x >= x1 && pos.x <= x2 && pos.y >= y1 && pos.y <= y2 && pos.z >= z1 && pos.z <= z2;
        }

        @Override
        protected Component describe() {
            int cx = (int) Math.round((x1 + x2) / 2.0);
            int cy = (int) Math.round((y1 + y2) / 2.0);
            int cz = (int) Math.round((z1 + z2) / 2.0);
            return Questlines.API.translatable("objective.in_area", cx, cy, cz);
        }

        @Override
        protected @Nullable ItemStackTemplate defaultIcon() {
            return new ItemStackTemplate(Items.RECOVERY_COMPASS);
        }

        /** The center of the area, so the quest book can show where to go, named after the objective's title if it has one. */
        @Override
        public Waypoint waypoint() {
            return new Waypoint((int) Math.floor((x1 + x2) / 2.0), (int) Math.floor((y1 + y2) / 2.0),
                    (int) Math.floor((z1 + z2) / 2.0), dimension, title);
        }
    }
}
