package com.ghosts.abyss.mixin;

import com.ghosts.abyss.angel.JacobsTrumpet;
import com.ghosts.abyss.yuta.ClientYutaTechniqueCache;
import com.ghosts.abyss.technique.TechniqueCooldownManager;
import com.ghosts.abyss.angel.TechniqueExtinguishment;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.mcreator.jujutsucraft.procedures.ResetCounterProcedure;
import net.mcreator.jujutsucraft.procedures.TechniqueDecideProcedure;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets="net.mcreator.jujutsucraft.procedures.KeyStartTechniqueOnKeyPressedProcedure",remap=false)
public class YutaTechniqueKeyHookMixin {
    @Inject(method="execute",at=@At("HEAD"),cancellable=true,remap=false)
    private static void jslop$yutaRegisteredActivate(LevelAccessor world,double x,double y,double z,Entity entity,CallbackInfo ci) {
        if (!(entity instanceof Player player)) return;
        var v = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (v == null || (v.SecondTechnique ? v.PlayerCurseTechnique2 : v.PlayerCurseTechnique) != 5D
                || v.PlayerSelectCurseTechnique < 100D) return;
        int index = (int)v.PlayerSelectCurseTechnique - 100;
        ci.cancel();
        if (world.isClientSide()) {
            var entries = ClientYutaTechniqueCache.getAll();
            if (index < 0 || index >= entries.size() || !entries.get(index).enabled()) return;
            double skill = entries.get(index).skill();
            // A trumpet is an item grant, not a native client cast.
            if (skill == JacobsTrumpet.SKILL) return;
            ResetCounterProcedure.execute(entity);
            entity.getPersistentData().putDouble("skill", skill);
            entity.getPersistentData().putBoolean("PRESS_Z", true);
            return;
        }
        if (!(player instanceof ServerPlayer p)) return;
        var list = p.getPersistentData().getList("jslop_yuta_registered", Tag.TAG_COMPOUND);
        if (index < 0 || index >= list.size() || !com.ghosts.abyss.yuta.YutaTechniqueRegistry.enabled(list.getCompound(index))) return;
        var entry = list.getCompound(index);
        int skill = (int)Math.round(entry.getDouble("skill"));
        // This is the original handler which previously started JC skill 2815.
        // Branch before changing counters, CE, effects or individual cooldowns.
        if (skill == JacobsTrumpet.SKILL) {
            JacobsTrumpet.summonCopied(p);
            return;
        }
        boolean domain = p.hasEffect(JujutsucraftModMobEffects.DOMAIN_EXPANSION.get())
                && !p.getPersistentData().getBoolean("Failed");
        if (!JacobsTrumpet.rikaPresent(p) && !domain) {
            p.displayClientMessage(Component.translatable("message.abyss.yuta_rika_required"), true);
            return;
        }
        if (!p.isAlive() || p.isSpectator() || JacobsTrumpet.active(p) || TechniqueExtinguishment.blocked(p)
                || p.getPersistentData().getDouble("skill") != 0D
                || p.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get())
                || p.hasEffect(JujutsucraftModMobEffects.STUN.get())
                || p.hasEffect(JujutsucraftModMobEffects.UNSTABLE.get())
                || TechniqueCooldownManager.getPostDomainRemainingTicks(p) > 0
                || (!p.isCreative() && TechniqueCooldownManager.isOnCooldown(p, skill))) return;
        double cooldown = entry.getDouble("cooldown_ticks");
        TechniqueDecideProcedure.execute(p,false,false,entry.getDouble("ce_cost"),5D,100D+index,entry.getString("name"));
        if (!p.isCreative() && v.PlayerCursePower < v.PlayerSelectCurseTechniqueCost) {
            p.displayClientMessage(Component.literal("Not enough cursed energy."),true);
            return;
        }
        if (!p.isCreative()) v.PlayerCursePower -= v.PlayerSelectCurseTechniqueCost;
        v.syncPlayerVariables(p);
        p.getPersistentData().putDouble("skill",skill);
        p.getPersistentData().putDouble("COOLDOWN_TICKS",cooldown);
        p.getPersistentData().putBoolean("PRESS_Z",true);
        p.addEffect(new MobEffectInstance(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get(),Integer.MAX_VALUE,0,false,false));
        if (!p.isCreative()) TechniqueCooldownManager.startCooldown(p,skill,(int)cooldown);
    }
}
