package com.daqem.questlines.block;

import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.ArrayList;
import java.util.List;

/**
 * Settings of a Quest Board, and the repeating quests of the book for its daily mode. Clients do not know which quests
 * repeat, so the board sends that list along.
 */
public class QuestBoardBlockEntity extends QuestBlockEntity {

    private static final int REFRESH_TICKS = 100;

    private List<Identifier> daily = List.of();
    private QuestBook dailyBook;

    public QuestBoardBlockEntity(BlockPos pos, BlockState state) {
        super(QuestlinesBlocks.QUEST_BOARD_ENTITY.get(), WorldBlockType.QUEST_BOARD, pos, state);
    }

    public boolean isDaily() {
        return setting(WorldBlockSettings.MODE).equals(WorldBlockSettings.MODE_DAILY);
    }

    public List<Identifier> daily() {
        return daily;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, QuestBoardBlockEntity board) {
        QuestBook book = QuestBook.get();
        if (board.dailyBook == book && level.getGameTime() % REFRESH_TICKS != Math.floorMod(pos.hashCode(), REFRESH_TICKS)) {
            return;
        }
        board.dailyBook = book;
        List<Identifier> repeating = new ArrayList<>();
        if (board.isDaily()) {
            for (Quest quest : book.quests()) {
                if (quest.timing().repeats()) {
                    repeating.add(quest.id());
                }
            }
        }
        if (!repeating.equals(board.daily)) {
            board.daily = List.copyOf(repeating);
            board.changed();
        }
    }

    @Override
    protected void settingsChanged() {
        dailyBook = null;
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        daily = input.read("daily", Identifier.CODEC.listOf()).orElse(List.of());
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        if (!daily.isEmpty()) {
            output.store("daily", Identifier.CODEC.listOf(), daily);
        }
    }
}
