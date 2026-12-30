package com.daqem.questlines.book.reward;

import com.daqem.questlines.Questlines;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringUtil;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/**
 * Applies a status effect, e.g. {@code {"type": "effect", "effect": "minecraft:strength", "duration": 600, "level": 2}}.
 * Duration is in seconds ({@code -1} for infinite) and level starts at 1, unlike vanilla's 0-based amplifier.
 */
public class EffectReward extends Reward {

    public static final Identifier TYPE = Identifier.fromNamespaceAndPath(Questlines.MOD_ID, "effect");
    public static final int INFINITE = -1;

    private final Holder<MobEffect> effect;
    private final int durationSeconds;
    private final int amplifier;
    private final boolean showParticles;

    public EffectReward(@Nullable Component title, @Nullable ItemStackTemplate icon, Holder<MobEffect> effect,
                        int durationSeconds, int amplifier, boolean showParticles) {
        super(title, icon);
        this.effect = effect;
        this.durationSeconds = durationSeconds;
        this.amplifier = amplifier;
        this.showParticles = showParticles;
    }

    @Override
    public Identifier type() {
        return TYPE;
    }

    private MobEffectInstance instance() {
        int ticks = durationSeconds == INFINITE ? MobEffectInstance.INFINITE_DURATION : durationSeconds * 20;
        return new MobEffectInstance(effect, ticks, amplifier, false, showParticles);
    }

    @Override
    public void grant(ServerPlayer player) {
        player.addEffect(instance());
    }

    @Override
    protected Component describe() {
        Component name = effect.value().getDisplayName();
        if (amplifier > 0) {
            name = Component.translatable("potion.withAmplifier", name, Component.translatable("potion.potency." + amplifier));
        }
        Component duration = durationSeconds == INFINITE
                ? Component.translatable("effect.duration.infinite")
                : Component.literal(StringUtil.formatTickDuration(durationSeconds * 20, 20.0F));
        return Questlines.API.translatable("reward.effect", name, duration);
    }

    @Override
    protected @Nullable ItemStackTemplate defaultIcon() {
        PotionContents contents = new PotionContents(Optional.empty(), Optional.of(effect.value().getColor()), List.of(instance()), Optional.empty());
        return new ItemStackTemplate(Items.POTION, DataComponentPatch.builder().set(DataComponents.POTION_CONTENTS, contents).build());
    }
}
