package com.ghosts.abyss.combat;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;

/** Use the actual attacking stack, including custom weapon attribute NBT. */
final class CombatWeaponDamage {
    private CombatWeaponDamage() {}

    static double baseDamage(ItemStack weapon, double baseline) {
        if (weapon.isEmpty()) return baseline;
        // Preserve the existing 9-point physical baseline. A weapon whose own
        // vanilla damage is higher gets that base instead. Do not count the
        // player's Strength/grade here; JC DamageFix still handles them.
        double base = 1D, additive = 0D, multiplyBase = 0D, multiplyTotal = 1D;
        for (AttributeModifier modifier : weapon.getAttributeModifiers(EquipmentSlot.MAINHAND)
                .get(Attributes.ATTACK_DAMAGE)) {
            double value = modifier.getAmount();
            if (!Double.isFinite(value)) continue;
            switch (modifier.getOperation()) {
                case ADDITION -> additive += value;
                case MULTIPLY_BASE -> multiplyBase += value;
                case MULTIPLY_TOTAL -> multiplyTotal *= 1D + value;
            }
        }
        base += additive;
        base = base * (1D + multiplyBase) * multiplyTotal;
        return Double.isFinite(base) ? Math.max(baseline, base) : baseline;
    }
}
