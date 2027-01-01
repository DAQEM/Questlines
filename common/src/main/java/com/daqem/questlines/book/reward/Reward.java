package com.daqem.questlines.book.reward;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStackTemplate;
import org.jetbrains.annotations.Nullable;

/**
 * Something a player receives when claiming a quest.
 */
public abstract class Reward {

    protected final @Nullable Component title;
    protected final @Nullable ItemStackTemplate icon;
    private RewardScope scope = RewardScope.MEMBER;

    protected Reward(@Nullable Component title, @Nullable ItemStackTemplate icon) {
        this.title = title;
        this.icon = icon;
    }

    public abstract Identifier type();

    /** Who receives this reward on a team or server quest. */
    public RewardScope scope() {
        return scope;
    }

    /** Sets {@link #scope()} while the book is parsed. */
    public Reward withScope(RewardScope scope) {
        this.scope = scope;
        return this;
    }

    public abstract void grant(ServerPlayer player);

    protected abstract Component describe();

    protected abstract @Nullable ItemStackTemplate defaultIcon();

    /** Stack count drawn on the reward slot. */
    public int displayCount() {
        return 1;
    }

    public Component displayText() {
        return title != null ? title : describe();
    }

    public @Nullable ItemStackTemplate displayIcon() {
        return icon != null ? icon : defaultIcon();
    }

    /**
     * The item the player receives ({@link #displayCount()} of it), or null when this reward gives no item. Recipe
     * viewers list rewards with an item as outputs.
     */
    public @Nullable ItemStackTemplate receivedItem() {
        return null;
    }
}
