package com.daqem.questlines.book.objective;

import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.progress.PlayerQuestData;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStackTemplate;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * One thing a player has to do for a quest, with a target count.
 */
public abstract class Objective {

    protected final String id;
    protected final int count;
    protected final boolean optional;
    protected final boolean hiddenUntilPrevious;
    protected final @Nullable Component title;
    protected final @Nullable ItemStackTemplate icon;

    protected Objective(ObjectiveProperties properties) {
        this.id = properties.id();
        this.count = Math.max(1, properties.count());
        this.optional = properties.optional();
        this.hiddenUntilPrevious = properties.hiddenUntilPrevious();
        this.title = properties.title();
        this.icon = properties.icon();
    }

    /** Objective id, unique within its quest. Used as the key for saved progress. */
    public String id() {
        return id;
    }

    /** Target count. Progress is capped at this value. */
    public int count() {
        return count;
    }

    public boolean optional() {
        return optional;
    }

    public boolean hiddenUntilPrevious() {
        return hiddenUntilPrevious;
    }

    public abstract Identifier type();

    public abstract ObjectiveKind kind();

    /** What {@link #count()} measures, for showing progress; millibuckets for fluid objectives. */
    public ObjectiveUnit unit() {
        return ObjectiveUnit.COUNT;
    }

    /** Text generated from the objective's settings, used when no title is set. */
    protected abstract Component describe();

    /** Icon generated from the objective's settings, used when no icon is set. */
    protected abstract @Nullable ItemStackTemplate defaultIcon();

    public Component displayText() {
        return title != null ? title : describe();
    }

    public @Nullable ItemStackTemplate displayIcon() {
        return icon != null ? icon : defaultIcon();
    }

    /** Most icons the quest book cycles through for one objective. */
    public static final int MAX_ICONS = 32;

    /**
     * Icons the quest book cycles through: every item of a tag or of a multi-target objective. An explicit
     * {@code icon} wins; objectives with a single target return just {@link #displayIcon()}.
     */
    public List<ItemStackTemplate> displayIcons() {
        if (icon != null) {
            return List.of(icon);
        }
        List<ItemStackTemplate> icons = defaultIcons();
        if (!icons.isEmpty()) {
            return icons.size() > MAX_ICONS ? List.copyOf(icons.subList(0, MAX_ICONS)) : icons;
        }
        ItemStackTemplate single = defaultIcon();
        return single == null ? List.of() : List.of(single);
    }

    /** Every icon of a tag or multi-target objective, or empty to use {@link #defaultIcon()} alone. */
    protected List<ItemStackTemplate> defaultIcons() {
        return List.of();
    }

    /** A place this objective points the player to, shown as a waypoint in the quest book, or null. */
    public com.daqem.questlines.book.@Nullable Waypoint waypoint() {
        return null;
    }

    /**
     * Evaluates a {@link ObjectiveKind#STATE} objective for a player and returns its current progress count
     * ({@code 0..count()}), or {@code -1} if this objective is not state-evaluated.
     */
    public int evaluate(ServerPlayer player, QuestBook book, PlayerQuestData data) {
        return -1;
    }

    /**
     * Whether a {@link ObjectiveKind#STATE} objective latches once satisfied rather than reverting when the condition
     * stops holding (for example leaving a biome or area). Inventory checks ({@link HaveItemObjective}) override this
     * to {@code false} so the count stays live until the quest completes.
     */
    public boolean sticky() {
        return true;
    }

    /**
     * Changes that can alter the result of {@link #evaluate}. Override to let the engine skip the interval poll; the
     * default {@link StateTrigger#POLL} keeps existing third-party objectives working unchanged.
     */
    public Set<StateTrigger> triggers() {
        return EnumSet.of(StateTrigger.POLL);
    }

    /**
     * Whether this {@link ObjectiveKind#HAND_IN} objective takes a resource handed in by a block such as the Submission
     * Station. Each taken unit (item or millibucket) adds one progress.
     */
    public boolean acceptsHandIn(HandIn resource) {
        return false;
    }

    /**
     * Returns how much progress a manual submit can currently add (up to {@code missing}) without mutating the player.
     */
    public int peekSubmit(ServerPlayer player, int missing) {
        return missing;
    }

    /**
     * Consumes resources for a manual submit (up to {@code amount}) and returns how much progress was actually added.
     */
    public int consumeForSubmit(ServerPlayer player, int amount) {
        return amount;
    }

    /**
     * Why a manual submit took nothing although the player has something this objective takes, shown to the player;
     * null when there is nothing to explain. Called when {@link #peekSubmit} returned 0.
     */
    public @Nullable Component whyNothingSubmitted(ServerPlayer player, int missing) {
        return null;
    }
}
