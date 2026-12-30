package com.daqem.questlines.block;

import com.daqem.questlines.book.objective.HandIn;
import com.daqem.questlines.engine.HandIns;
import com.daqem.questlines.team.Teams;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.function.Function;

/**
 * Takes items from hoppers and pipes, and fluid from pipes, for the {@code submit_item} and {@code submit_fluid}
 * objectives of its owner ({@code binding: player}) or of the owner's team ({@code binding: team}, team and server
 * scoped quests only).
 * <p>
 * The station never stores what no quest needs: it only accepts what the quests of an online owner (or team member)
 * take right now, so a hopper keeps its items while nobody is online. Items go through a one-slot buffer that is handed
 * in at once; anything left in it is retried every second and dropped when the station is broken.
 */
public class SubmissionStationBlockEntity extends QuestBlockEntity implements WorldlyContainer {

    private static final int[] SLOTS = {0};
    private static final int RETRY_TICKS = 20;

    private ItemStack buffer = ItemStack.EMPTY;
    /** The owner's team when the owner was last seen online, for team stations while the owner is away. */
    private @Nullable String team;
    private boolean flushing;
    private @Nullable Object fluidHandler;

    public SubmissionStationBlockEntity(BlockPos pos, BlockState state) {
        super(QuestlinesBlocks.SUBMISSION_STATION_ENTITY.get(), WorldBlockType.SUBMISSION_STATION, pos, state);
    }

    public boolean isTeamBound() {
        return setting(WorldBlockSettings.BINDING).equals(WorldBlockSettings.BINDING_TEAM);
    }

    public @Nullable String team() {
        return team;
    }

    public ItemStack buffer() {
        return buffer;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, SubmissionStationBlockEntity station) {
        if (!station.buffer.isEmpty() && (level.getGameTime() + Math.floorMod(pos.hashCode(), RETRY_TICKS)) % RETRY_TICKS == 0) {
            station.flush();
        }
    }

    /** The online player whose quests the station hands in for, or null when nobody is online. */
    public @Nullable ServerPlayer actor() {
        if (!(level instanceof ServerLevel serverLevel) || owner() == null || !worldBlockType().enabled()) {
            return null;
        }
        ServerPlayer owner = serverLevel.getServer().getPlayerList().getPlayer(owner());
        if (!isTeamBound()) {
            return owner;
        }
        if (owner != null) {
            String current = Teams.team(owner);
            if (!Objects.equals(current, team)) {
                team = current;
                setChanged();
            }
            return current == null ? null : owner;
        }
        if (team == null) {
            return null;
        }
        for (ServerPlayer player : serverLevel.getServer().getPlayerList().getPlayers()) {
            if (team.equals(Teams.team(player))) {
                return player;
            }
        }
        return null;
    }

    /**
     * The loader's fluid handler for this station, created once so every pipe shares its transaction state. The
     * Fabric and NeoForge modules register it as the station's fluid capability.
     */
    @SuppressWarnings("unchecked")
    public <T> T fluidHandler(Function<SubmissionStationBlockEntity, T> factory) {
        if (fluidHandler == null) {
            fluidHandler = factory.apply(this);
        }
        return (T) fluidHandler;
    }

    /** Hands in up to {@code amount} of the items; returns how many the quests took. */
    public int acceptItems(ItemStack stack, int amount, boolean simulate) {
        ServerPlayer actor = actor();
        if (actor == null || stack.isEmpty()) {
            return 0;
        }
        return HandIns.handIn(actor, new HandIn.Items(stack), amount, isTeamBound(), simulate);
    }

    /** Hands in up to {@code amount} millibuckets of fluid; returns how much the quests took. Used by pipes. */
    public int acceptFluid(Fluid fluid, DataComponentPatch components, int amount, boolean simulate) {
        ServerPlayer actor = actor();
        if (actor == null || amount <= 0) {
            return 0;
        }
        return HandIns.handIn(actor, new HandIn.Fluid(fluid, components), amount, isTeamBound(), simulate);
    }

    /** How many more of these items fit: what the quests still take, less what already waits in the buffer. */
    private int room(ItemStack stack) {
        if (!buffer.isEmpty() && !ItemStack.isSameItemSameComponents(buffer, stack)) {
            return 0;
        }
        return Math.max(0, acceptItems(stack, stack.getMaxStackSize(), true) - buffer.getCount());
    }

    private void flush() {
        if (flushing || buffer.isEmpty() || level == null || level.isClientSide()) {
            return;
        }
        flushing = true;
        try {
            int taken = acceptItems(buffer, buffer.getCount(), false);
            if (taken > 0) {
                buffer.shrink(taken);
                if (buffer.isEmpty()) {
                    buffer = ItemStack.EMPTY;
                }
                super.setChanged();
            }
        } finally {
            flushing = false;
        }
    }

    // ----------------------------------------------------------- container

    @Override
    public int[] getSlotsForFace(Direction direction) {
        return SLOTS;
    }

    @Override
    public boolean canPlaceItemThroughFace(int slot, ItemStack itemStack, @Nullable Direction direction) {
        return canPlaceItem(slot, itemStack);
    }

    @Override
    public boolean canTakeItemThroughFace(int slot, ItemStack itemStack, Direction direction) {
        return false;
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack itemStack) {
        return slot == 0 && level != null && !level.isClientSide() && room(itemStack) > 0;
    }

    @Override
    public int getMaxStackSize(ItemStack itemStack) {
        // Wrappers that insert whole stacks (pipes, NeoForge and Fabric transfer) insert only what the quests take.
        return Math.max(buffer.getCount(), Math.min(itemStack.getMaxStackSize(), buffer.getCount() + room(itemStack)));
    }

    @Override
    public int getContainerSize() {
        return 1;
    }

    @Override
    public boolean isEmpty() {
        return buffer.isEmpty();
    }

    @Override
    public ItemStack getItem(int slot) {
        return slot == 0 ? buffer : ItemStack.EMPTY;
    }

    @Override
    public ItemStack removeItem(int slot, int count) {
        if (slot != 0 || buffer.isEmpty() || count <= 0) {
            return ItemStack.EMPTY;
        }
        ItemStack removed = buffer.split(count);
        super.setChanged();
        return removed;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        if (slot != 0) {
            return ItemStack.EMPTY;
        }
        ItemStack removed = buffer;
        buffer = ItemStack.EMPTY;
        return removed;
    }

    @Override
    public void setItem(int slot, ItemStack itemStack) {
        if (slot != 0) {
            return;
        }
        buffer = itemStack;
        super.setChanged();
        flush();
    }

    @Override
    public void setChanged() {
        super.setChanged();
        // Hoppers grow the buffer stack directly and then call setChanged.
        flush();
    }

    @Override
    public boolean stillValid(Player player) {
        return Container.stillValidBlockEntity(this, player);
    }

    @Override
    public void clearContent() {
        buffer = ItemStack.EMPTY;
    }

    // ----------------------------------------------------------- saving

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        buffer = input.read("buffer", ItemStack.CODEC).orElse(ItemStack.EMPTY);
        team = input.getString("team").orElse(null);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        if (!buffer.isEmpty()) {
            output.store("buffer", ItemStack.CODEC, buffer);
        }
        if (team != null) {
            output.putString("team", team);
        }
    }
}
