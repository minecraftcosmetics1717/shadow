package com.ghosts.abyss.mixin;

import com.ghosts.abyss.domain.core.AbyssDomainCast;
import com.ghosts.abyss.ishigori.GraniteBlast;
import com.ghosts.abyss.ishigori.DischargePunch;
import com.ghosts.abyss.ishigori.RapidGraniteBlast;
import com.ghosts.abyss.ishigori.MultipleGraniteBlast;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.CursedTechniqueIshigoriProcedure", remap = false)
public class RyuDomainExecuteMixin {
    private static final double DOMAIN_SKILL = 1220.0D;

    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$replaceRyuDomain(LevelAccessor world, double x, double y,
                                                double z, Entity entity, CallbackInfo ci) {
        if (entity == null) return;
        double skill = entity.getPersistentData().getDouble("skill");
        if (skill == GraniteBlast.SKILL && entity instanceof net.minecraft.world.entity.player.Player) {
            // Only replace a player's native beam. Keep original NPC behavior.
            if (entity instanceof ServerPlayer player) GraniteBlast.tick(player);
            ci.cancel();
            return;
        }
        if (skill == RapidGraniteBlast.SKILL && entity instanceof net.minecraft.world.entity.player.Player) {
            if (entity instanceof ServerPlayer player) RapidGraniteBlast.tick(player);
            ci.cancel();
            return;
        }
        if (skill == MultipleGraniteBlast.SKILL && entity instanceof net.minecraft.world.entity.player.Player) {
            if (entity instanceof ServerPlayer player) MultipleGraniteBlast.tick(player);
            ci.cancel();
            return;
        }
        if (skill == DischargePunch.SKILL && entity instanceof net.minecraft.world.entity.player.Player) {
            if (entity instanceof ServerPlayer player) DischargePunch.tick(player);
            ci.cancel();
            return;
        }
        if (skill != DOMAIN_SKILL) return;
        ci.cancel();
        if (entity instanceof LivingEntity living) AbyssDomainCast.tickRyuDomain(world, living);
    }
}
