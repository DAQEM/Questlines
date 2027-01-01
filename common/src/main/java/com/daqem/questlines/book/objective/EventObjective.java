package com.daqem.questlines.book.objective;

import com.daqem.arc.api.action.IAction;
import com.daqem.questlines.Questlines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStackTemplate;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Supplier;

/**
 * Counts occurrences of an Arc action that passes its conditions. Created from a preset
 * ({@code break_block}, {@code craft}, ...) or from a raw {@code arc} objective.
 */
public class EventObjective extends Objective {

    private final Identifier type;
    private final CountMode countMode;
    private final Component description;
    private final Supplier<@Nullable ItemStackTemplate> defaultIcon;
    private final IAction action;
    private Supplier<List<ItemStackTemplate>> defaultIcons = List::of;

    public EventObjective(ObjectiveProperties properties, Identifier type, CountMode countMode, Component description,
                          @Nullable ItemStackTemplate defaultIcon, IAction action) {
        this(properties, type, countMode, description, () -> defaultIcon, action);
    }

    /**
     * @param defaultIcon resolved lazily: the book is parsed before item components and tags of a reload are bound,
     *                    so icons that need them (spawn eggs, tag contents) can only be looked up afterwards
     */
    public EventObjective(ObjectiveProperties properties, Identifier type, CountMode countMode, Component description,
                          Supplier<@Nullable ItemStackTemplate> defaultIcon, IAction action) {
        super(properties);
        this.type = type;
        this.countMode = countMode;
        this.description = description;
        this.defaultIcon = defaultIcon;
        this.action = action;
    }

    /**
     * Sets every icon of the objective's targets (tag members, several blocks or mobs), resolved lazily like the
     * default icon. The quest book cycles through them.
     */
    public EventObjective withIcons(Supplier<List<ItemStackTemplate>> icons) {
        this.defaultIcons = icons;
        return this;
    }

    @Override
    protected List<ItemStackTemplate> defaultIcons() {
        return defaultIcons.get();
    }

    /** The Arc action that drives this objective. Its single reward advances the objective. */
    public IAction action() {
        return action;
    }

    public CountMode countMode() {
        return countMode;
    }

    @Override
    public Identifier type() {
        return type;
    }

    @Override
    public ObjectiveKind kind() {
        return ObjectiveKind.EVENT;
    }

    @Override
    protected Component describe() {
        return description;
    }

    @Override
    protected @Nullable ItemStackTemplate defaultIcon() {
        return defaultIcon.get();
    }

    public static Identifier presetType(String preset) {
        return Questlines.API.getId(preset);
    }
}
