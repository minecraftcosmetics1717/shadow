package com.ghosts.abyss.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Pseudo
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.TechniqueDecideProcedure", remap = false)
public class DomainDisplayMixin {
    private static final double DOMAIN_SLOT = 20.0D;
    @ModifyVariable(method = "execute", at = @At("HEAD"), argsOnly = true, ordinal = 0, remap = false)
    private static String abyss$domainDisplayName(String originalName, net.minecraft.world.entity.Entity entity,
            boolean passive, boolean physical, double cost, double playerCT, double playerSelect) {
        if (playerSelect != DOMAIN_SLOT) return originalName;
        return switch ((int) playerCT) {
            case 2 -> "Infinite Void";
            case 4 -> "Coffin of the Iron Mountain";
            case 5 -> "Authentic Mutual Love";
            case 6 -> "Chimera Shadow Garden";
            case 8 -> "Horizon of the Captivating Skandha";
            case 9 -> "Overwhelming Burden of Atlas";
            case 10 -> "Hearth of the Unblossomed";
            case 12 -> "All-Satiating Flavor Festival";
            case 15 -> "Self-Embodiment of Perfection";
            case 18 -> "Womb Profusion";
            case 19 -> "Time Cell Moon Palace";
            case 24 -> "Distant Winds of Commitment";
            case 27 -> "Deadly Sentencing";
            case 28 -> "Sanctuary of Divine Light";
            case 29 -> "Idle Death Gamble";
            case 38 -> "Haven of the Forsaken";
            case 39 -> "Threefold Affliction";
            default -> originalName;
        };
    }
}
