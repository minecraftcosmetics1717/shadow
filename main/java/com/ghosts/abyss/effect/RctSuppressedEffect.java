package com.ghosts.abyss.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.item.ItemStack;
import java.util.List;

/** A separate timer, not technique burnout or ordinary fatigue. */
public final class RctSuppressedEffect extends MobEffect {
    public RctSuppressedEffect() {
        super(MobEffectCategory.HARMFUL, 0xA52A48);
    }

    @Override public List<ItemStack> getCurativeItems() {
        return List.of();
    }
}
