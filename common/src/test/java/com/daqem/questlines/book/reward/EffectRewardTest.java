package com.daqem.questlines.book.reward;

import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EffectRewardTest {

    private static MobEffectInstance iconEffect(EffectReward reward) {
        ItemStackTemplate icon = reward.displayIcon();
        assertSame(Items.POTION, icon.item().value());
        PotionContents contents = icon.components().get(DataComponentMap.EMPTY, DataComponents.POTION_CONTENTS);
        assertEquals(1, contents.customEffects().size());
        return contents.customEffects().getFirst();
    }

    @Test
    void iconIsAPotionOfTheEffect() {
        EffectReward reward = new EffectReward(null, null, MobEffects.STRENGTH, 30, 1, true);
        assertEquals("questlines:effect", reward.type().toString());
        MobEffectInstance effect = iconEffect(reward);
        assertEquals(MobEffects.STRENGTH, effect.getEffect());
        assertEquals(600, effect.getDuration(), "seconds become ticks");
        assertEquals(1, effect.getAmplifier());
        assertTrue(effect.isVisible());
        assertFalse(effect.isAmbient());
        PotionContents contents = reward.displayIcon().components().get(DataComponentMap.EMPTY, DataComponents.POTION_CONTENTS);
        assertEquals(MobEffects.STRENGTH.value().getColor(), contents.customColor().orElseThrow());
    }

    @Test
    void infiniteDurationAndHiddenParticles() {
        MobEffectInstance effect = iconEffect(new EffectReward(null, null, MobEffects.NIGHT_VISION, EffectReward.INFINITE, 0, false));
        assertTrue(effect.isInfiniteDuration());
        assertEquals(0, effect.getAmplifier());
        assertFalse(effect.isVisible());
    }

    @Test
    void anExplicitIconWins() {
        ItemStackTemplate icon = new ItemStackTemplate(Items.BLAZE_POWDER);
        assertSame(icon, new EffectReward(null, icon, MobEffects.STRENGTH, 10, 0, true).displayIcon());
    }
}
