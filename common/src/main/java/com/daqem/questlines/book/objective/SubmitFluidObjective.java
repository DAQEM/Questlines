package com.daqem.questlines.book.objective;

import com.daqem.questlines.Questlines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.Nullable;

/**
 * Hand in an amount of fluid, counted in millibuckets ({@code count}). Pipes put fluid in through a Submission
 * Station; from the quest book, fluid is poured out of the containers in the inventory (see {@link ItemFluids}):
 * filled buckets come back empty, and tanks from other mods give exactly what is missing. A bucket is never emptied
 * for less than 1000 missing millibuckets.
 */
public class SubmitFluidObjective extends Objective {

    public static final Identifier TYPE = Identifier.fromNamespaceAndPath(Questlines.MOD_ID, "submit_fluid");
    public static final int BUCKET = 1000;

    private final FluidMatcher fluid;

    public SubmitFluidObjective(ObjectiveProperties properties, FluidMatcher fluid) {
        super(properties);
        this.fluid = fluid;
    }

    public FluidMatcher fluid() {
        return fluid;
    }

    @Override
    public Identifier type() {
        return TYPE;
    }

    @Override
    public ObjectiveKind kind() {
        return ObjectiveKind.HAND_IN;
    }

    @Override
    public ObjectiveUnit unit() {
        return ObjectiveUnit.MILLIBUCKETS;
    }

    @Override
    protected Component describe() {
        return Questlines.API.translatable("objective.submit_fluid", formatAmount(count), fluid.name());
    }

    /** "3 buckets" for whole buckets, "250 mB" otherwise. */
    public static Component formatAmount(int millibuckets) {
        if (millibuckets == BUCKET) {
            return Component.translatable("questlines.objective.fluid_bucket");
        }
        if (millibuckets % BUCKET == 0) {
            return Component.translatable("questlines.objective.fluid_buckets", millibuckets / BUCKET);
        }
        return Component.translatable("questlines.objective.fluid_millibuckets", millibuckets);
    }

    @Override
    protected @Nullable ItemStackTemplate defaultIcon() {
        return fluid.icon();
    }

    @Override
    public boolean acceptsHandIn(HandIn resource) {
        return resource instanceof HandIn.Fluid(Fluid type, var components)
                && components.isEmpty() && fluid.matches(type);
    }

    @Override
    public int peekSubmit(ServerPlayer player, int missing) {
        return ItemFluids.drain(player, this::acceptsHandIn, missing, true);
    }

    @Override
    public int consumeForSubmit(ServerPlayer player, int amount) {
        return ItemFluids.drain(player, this::acceptsHandIn, amount, false);
    }

    /**
     * The player has the fluid, but only in containers that cannot pour as little as is missing (a bucket while less
     * than 1000 mB is missing): nothing is taken, so no fluid is wasted, and the player is told why.
     */
    @Override
    public @Nullable Component whyNothingSubmitted(ServerPlayer player, int missing) {
        if (ItemFluids.drain(player, this::acceptsHandIn, Integer.MAX_VALUE, true) <= 0) {
            return null;
        }
        return Component.translatableWithFallback("questlines.message.fluid_too_little_missing",
                "Nothing was handed in: only %s of %s is still needed, and a bucket holds 1000 mB. Pour the rest from a tank or through a Submission Station.",
                formatAmount(missing), fluid.name());
    }
}
