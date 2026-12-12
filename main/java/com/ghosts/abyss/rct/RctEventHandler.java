package com.ghosts.abyss.rct;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.ghosts.abyss.AbyssGamerules;
import com.ghosts.abyss.tenshadows.RoundDeerBehavior;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;
import net.minecraftforge.registries.ForgeRegistries;

@EventBusSubscriber(modid = "abyss", bus = Bus.FORGE)
public class RctEventHandler {
   private static final Map<UUID, Boolean> holdingRctOutput = new ConcurrentHashMap<>();

   public static void setHoldingRctOutput(ServerPlayer player, boolean holding) {
      if (holding) {
         if (!RctPoints.isOutputUnlocked(player)) {
            holdingRctOutput.remove(player.getUUID());
            return;
         }
         holdingRctOutput.put(player.getUUID(), true);
      } else {
         holdingRctOutput.remove(player.getUUID());
      }
   }

   @SubscribeEvent
   public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
      holdingRctOutput.remove(event.getEntity().getUUID());
   }

   @SubscribeEvent
   public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
      if (event.phase != Phase.END) return;
      Player playerEntity = event.player;
      if (playerEntity.level().isClientSide()) return;
      if (!(playerEntity instanceof ServerPlayer player)) return;
      if (!AbyssGamerules.isEnabled(player, AbyssGamerules.REVERSE_CURSED_TECHNIQUE)) return;

      // EXP and efficiency are now handled by the native personal-RCT mixin.
      MobEffect rctFx = ForgeRegistries.MOB_EFFECTS.getValue(new ResourceLocation("jujutsucraft", "reverse_cursed_technique"));
      MobEffect fatigueFx = ForgeRegistries.MOB_EFFECTS.getValue(new ResourceLocation("jujutsucraft", "fatigue"));
      boolean deerOutput = RoundDeerBehavior.isAuraRct(player);

      // Preserve existing proficiency behavior for the player's own RCT.
      float divisor = RctPoints.getProficiencyDivisor(player);
      if (!deerOutput && RctProgression.personalRct(player) && divisor > 1.0F
              && rctFx != null && player.hasEffect(rctFx) && fatigueFx != null
              && player.hasEffect(fatigueFx) && player.getHealth() < player.getMaxHealth()) {
         MobEffectInstance inst = player.getEffect(fatigueFx);
         if (inst != null) {
            int reduction = Math.round((divisor - 1.0F) / divisor * 20.0F);
            if (reduction > 0) {
               int newDuration = inst.getDuration() - reduction;
               player.removeEffectNoUpdate(fatigueFx);
               if (newDuration > 0) {
                  player.addEffect(new MobEffectInstance(fatigueFx, newDuration, inst.getAmplifier(),
                          inst.isAmbient(), inst.isVisible(), inst.showIcon()));
               }
            }
         }
      }

      // RCT Output (hold key) — unchanged.
      if (holdingRctOutput.getOrDefault(player.getUUID(), false)) {
         if (!RctPoints.isOutputUnlocked(player)) {
            holdingRctOutput.remove(player.getUUID());
            return;
         }
         player.getCapability(net.mcreator.jujutsucraft.network.JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY, null).ifPresent(vars -> {
            boolean hasSixEyes = vars.FlagSixEyes;
            boolean hasSukuna = vars.flag_sukuna;
            double baseCost = 20.0;
            if (hasSixEyes) baseCost *= 0.10;
            if (hasSukuna) baseCost *= 0.50;
            if (vars.PlayerCursePower < baseCost) {
               holdingRctOutput.remove(player.getUUID());
               return;
            }
            vars.PlayerCursePower -= baseCost;
            vars.syncPlayerVariables(player);
            if (rctFx == null) return;
            AABB area = player.getBoundingBox().inflate(4.0);
            List<LivingEntity> targets = player.level().getEntitiesOfClass(LivingEntity.class, area);
            for (LivingEntity target : targets) {
               if (target == player) continue;
               target.setLastHurtByPlayer(player);
               target.addEffect(new MobEffectInstance(rctFx, 2, 1, false, true));
            }
         });
      }
   }
}
