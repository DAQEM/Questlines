package com.daqem.questlines.block;

import com.daqem.knot.Knot;
import com.daqem.knot.events.EventResult;
import com.daqem.knot.registry.Registry;
import com.daqem.knot.registry.RegistryEntry;
import com.daqem.knot.registry.creativetab.VanillaTabs;
import com.daqem.questlines.Questlines;
import com.daqem.questlines.item.QuestlinesItems;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;

import java.util.Set;
import java.util.function.Function;

/**
 * The world blocks (FEATURES.md section 8). They are always registered, so worlds that contain them load with any
 * config; {@code questlines-server.yaml} switches each one off instead (see {@link WorldBlockType}).
 * <p>
 * The Submission Station is a player block with a recipe. The Quest Board, Display, Barrier and Detector are set up by
 * quest book editors, like command blocks: they have no recipe and cannot be broken in survival.
 */
public final class QuestlinesBlocks {

    public static final Registry<Block> BLOCKS = Knot.REGISTRAR.createRegistry(BuiltInRegistries.BLOCK, Questlines.MOD_ID);
    public static final Registry<BlockEntityType<?>> BLOCK_ENTITIES = Knot.REGISTRAR.createRegistry(BuiltInRegistries.BLOCK_ENTITY_TYPE, Questlines.MOD_ID);

    public static final RegistryEntry<QuestBoardBlock> QUEST_BOARD = block("quest_board", QuestBoardBlock::new,
            p -> admin(p).mapColor(MapColor.WOOD).instrument(NoteBlockInstrument.BASS).sound(BlockSoundSets.WOOD));
    public static final RegistryEntry<SubmissionStationBlock> SUBMISSION_STATION = block("submission_station", SubmissionStationBlock::new,
            p -> p.mapColor(MapColor.METAL).requiresCorrectToolForDrops().strength(3.5F, 6.0F).sound(BlockSoundSets.METAL));
    public static final RegistryEntry<QuestDisplayBlock> QUEST_DISPLAY = block("quest_display", QuestDisplayBlock::new,
            p -> admin(p).mapColor(MapColor.COLOR_BLACK).sound(BlockSoundSets.METAL).lightLevel(state -> 7));
    public static final RegistryEntry<QuestBarrierBlock> QUEST_BARRIER = block("quest_barrier", QuestBarrierBlock::new,
            p -> admin(p).mapColor(MapColor.COLOR_YELLOW).sound(BlockSoundSets.GLASS).noOcclusion().dynamicShape()
                    .isValidSpawn((state, level, pos, type) -> false)
                    .isRedstoneConductor((state, level, pos) -> false)
                    .isSuffocating((state, level, pos) -> false)
                    .isViewBlocking((state, level, pos, box) -> false));
    public static final RegistryEntry<QuestDetectorBlock> QUEST_DETECTOR = block("quest_detector", QuestDetectorBlock::new,
            p -> admin(p).mapColor(MapColor.COLOR_RED).sound(BlockSoundSets.STONE).isRedstoneConductor((state, level, pos) -> false));

    public static final RegistryEntry<QuestBlockItem> QUEST_BOARD_ITEM = item("quest_board", QUEST_BOARD);
    public static final RegistryEntry<QuestBlockItem> SUBMISSION_STATION_ITEM = item("submission_station", SUBMISSION_STATION);
    public static final RegistryEntry<QuestBlockItem> QUEST_DISPLAY_ITEM = item("quest_display", QUEST_DISPLAY);
    public static final RegistryEntry<QuestBlockItem> QUEST_BARRIER_ITEM = item("quest_barrier", QUEST_BARRIER);
    public static final RegistryEntry<QuestBlockItem> QUEST_DETECTOR_ITEM = item("quest_detector", QUEST_DETECTOR);

    public static final RegistryEntry<BlockEntityType<QuestBoardBlockEntity>> QUEST_BOARD_ENTITY = BLOCK_ENTITIES.register("quest_board",
            () -> new BlockEntityType<>(QuestBoardBlockEntity::new, Set.of(QUEST_BOARD.get())));
    public static final RegistryEntry<BlockEntityType<SubmissionStationBlockEntity>> SUBMISSION_STATION_ENTITY = BLOCK_ENTITIES.register("submission_station",
            () -> new BlockEntityType<>(SubmissionStationBlockEntity::new, Set.of(SUBMISSION_STATION.get())));
    public static final RegistryEntry<BlockEntityType<QuestDisplayBlockEntity>> QUEST_DISPLAY_ENTITY = BLOCK_ENTITIES.register("quest_display",
            () -> new BlockEntityType<>(QuestDisplayBlockEntity::new, Set.of(QUEST_DISPLAY.get())));
    public static final RegistryEntry<BlockEntityType<QuestBarrierBlockEntity>> QUEST_BARRIER_ENTITY = BLOCK_ENTITIES.register("quest_barrier",
            () -> new BlockEntityType<>(QuestBarrierBlockEntity::new, Set.of(QUEST_BARRIER.get())));
    public static final RegistryEntry<BlockEntityType<QuestDetectorBlockEntity>> QUEST_DETECTOR_ENTITY = BLOCK_ENTITIES.register("quest_detector",
            () -> new BlockEntityType<>(QuestDetectorBlockEntity::new, Set.of(QUEST_DETECTOR.get())));

    private QuestlinesBlocks() {
    }

    /** Operator blocks: unbreakable in survival and blast proof, like command blocks. */
    private static BlockBehaviour.Properties admin(BlockBehaviour.Properties properties) {
        return properties.strength(-1.0F, 3600000.0F);
    }

    private static <T extends Block> RegistryEntry<T> block(String id, Function<BlockBehaviour.Properties, T> constructor,
                                                            Function<BlockBehaviour.Properties, BlockBehaviour.Properties> properties) {
        return BLOCKS.register(id, key -> constructor.apply(properties.apply(BlockBehaviour.Properties.of().setId(key))));
    }

    private static RegistryEntry<QuestBlockItem> item(String id, RegistryEntry<? extends QuestBlock> block) {
        return QuestlinesItems.ITEMS.register(id, key -> new QuestBlockItem(block.get(), new Item.Properties().setId(key).useBlockDescriptionPrefix()));
    }

    /** Registers the blocks; call before {@link QuestlinesItems#init()}, which registers their items. */
    public static void init() {
        BLOCKS.register();
        BLOCK_ENTITIES.register();
        BarrierAccess.init();
        Knot.CREATIVE_TABS_REGISTRY.modify(VanillaTabs.FUNCTIONAL_BLOCKS, populator -> {
            populator.add(SUBMISSION_STATION_ITEM.get());
            populator.add(QUEST_BOARD_ITEM.get());
            populator.add(QUEST_DISPLAY_ITEM.get());
            populator.add(QUEST_BARRIER_ITEM.get());
        });
        Knot.CREATIVE_TABS_REGISTRY.modify(VanillaTabs.REDSTONE_BLOCKS, populator -> populator.add(QUEST_DETECTOR_ITEM.get()));
        Knot.CREATIVE_TABS_REGISTRY.modify(VanillaTabs.OP_BLOCKS, populator -> {
            populator.add(QUEST_BOARD_ITEM.get());
            populator.add(QUEST_DISPLAY_ITEM.get());
            populator.add(QUEST_BARRIER_ITEM.get());
            populator.add(QUEST_DETECTOR_ITEM.get());
        });
        // A disabled station is not craftable.
        Knot.Events.Server.RECIPE_FILTER.register(holder -> {
            if (!WorldBlockType.SUBMISSION_STATION.enabled() && holder.key().identifier().equals(Questlines.API.getId("submission_station"))) {
                return EventResult.INTERRUPT_FALSE;
            }
            return EventResult.PASS;
        });
    }
}
