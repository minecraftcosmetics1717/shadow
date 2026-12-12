package com.ghosts.abyss.mixin;

import com.ghosts.abyss.rct.RctProgression;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;
import java.util.IdentityHashMap;

/** JC applies its actual heal through jjc_heal/setHealth, not LivingHealEvent. */
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.ReverseCursedTechniqueOnEffectActiveTickProcedure", remap = false)
public abstract class RctPersonalHealingMixin {
    @Unique
    private static final ThreadLocal<Map<ServerPlayer, Float>> ABYSS_RCT_BEFORE = ThreadLocal.withInitial(IdentityHashMap::new);

    @Inject(method = "execute", at = @At("HEAD"), remap = false)
    private static void abyss$beforePersonalHeal(LevelAccessor world, double x, double y, double z, Entity entity, CallbackInfo ci) {
        if (!(entity instanceof ServerPlayer player) || world.isClientSide()) return;
        var snapshots = ABYSS_RCT_BEFORE.get();
        snapshots.remove(player);
        if (RctProgression.personalRct(player)) snapshots.put(player, player.getHealth());
        if (snapshots.isEmpty()) ABYSS_RCT_BEFORE.remove();
    }

    @Inject(method = "execute", at = @At("RETURN"), remap = false)
    private static void abyss$afterPersonalHeal(LevelAccessor world, double x, double y, double z, Entity entity, CallbackInfo ci) {
        if (!(entity instanceof ServerPlayer player) || world.isClientSide()) return;
        var snapshots = ABYSS_RCT_BEFORE.get();
        Float before = snapshots.remove(player);
        if (snapshots.isEmpty()) ABYSS_RCT_BEFORE.remove();
        if (before != null) RctProgression.recordNativeHealing(player, before);
    }
}
