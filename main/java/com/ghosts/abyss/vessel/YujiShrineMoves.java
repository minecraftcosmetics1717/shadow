package com.ghosts.abyss.vessel;

import com.ghosts.abyss.soul.SoulAwareness;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.procedures.CleaveProcedure;
import net.mcreator.jujutsucraft.procedures.DismantleProcedure;
import net.mcreator.jujutsucraft.procedures.OpenProcedure;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LevelAccessor;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Preserve native execution IDs only for the duration of a procedure call.
 *  Yuji keeps his own selected skill, CE cost, and cooldown throughout the cast. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class YujiShrineMoves {
    public static final int DISMANTLE = 2109;
    public static final int DIVINE_FLAME = 2112;
    public static final int CLEAVE = 2115;
    public static final int WERE_YOU_ALWAYS_THIS_WEAK = 2116;
    public static final int SOUL_CUTTING_DISMANTLE = 2117;
    public static final int AUTO_HOMING_PIERCING_BLOOD = 2118;
    private static final String SOUL_TARGETS = "abyss_yuji_soul_cut_targets";
    // A conservative initial tuning: one quarter of Abyss's Soul Grasp formula per target per cast.
    private static final float SOUL_DAMAGE_SCALE = 0.25F;
    private record Cast(ServerPlayer player, int skill, int nativeSkill) {}
    private static final ThreadLocal<Cast> ACTIVE = new ThreadLocal<>();
    private YujiShrineMoves() {}

    public static boolean execute(LevelAccessor world, double x, double y, double z,
                                  ServerPlayer player, int skill) {
        if (skill != DISMANTLE && skill != CLEAVE && skill != SOUL_CUTTING_DISMANTLE
                && skill != DIVINE_FLAME && skill != WERE_YOU_ALWAYS_THIS_WEAK
                && skill != AUTO_HOMING_PIERCING_BLOOD) return false;
        if (!VesselAwakening.isItadori(player) || VesselPossession.isActive(player)
                || !YujiProgression.allowed(player, skill - 2100)) {
            VesselAwakening.clearCast(player);
            return true;
        }
        // Both dispatchers already route here. Retain 2116/2118 throughout
        // the addon calls so they cannot inherit another move's cooldown.
        if (skill == WERE_YOU_ALWAYS_THIS_WEAK || skill == AUTO_HOMING_PIERCING_BLOOD) {
            YujiEndgameAddonMoves.execute(world, x, y, z, player, skill);
            return true;
        }
        var data = player.getPersistentData();
        if (skill == SOUL_CUTTING_DISMANTLE && data.getDouble("cnt1") == 0D) data.remove(SOUL_TARGETS);
        int nativeSkill = skill == DISMANTLE ? 105 : skill == DIVINE_FLAME ? 107 : 106;
        Cast previous = ACTIVE.get();
        ACTIVE.set(new Cast(player, skill, nativeSkill));
        data.putDouble("skill", nativeSkill);
        try {
            if (skill == DISMANTLE) DismantleProcedure.execute(world, x, y, z, player);
            else if (skill == DIVINE_FLAME) {
                YujiEndgameAddonMoves.flameChant(player);
                OpenProcedure.execute(world, player);
            } else CleaveProcedure.execute(world, player);
        } finally {
            // A native procedure can legitimately finish by setting skill to zero.
            if (data.getDouble("skill") == nativeSkill) data.putDouble("skill", skill);
            else if (skill == SOUL_CUTTING_DISMANTLE) data.remove(SOUL_TARGETS);
            if (previous == null) ACTIVE.remove(); else ACTIVE.set(previous);
        }
        return true;
    }

    public static int cooldownSkill(ServerPlayer player, int skill) {
        Cast cast = ACTIVE.get();
        return cast != null && cast.player() == player && skill == cast.nativeSkill() ? cast.skill() : skill;
    }

    public static boolean executingYujiDismantle() {
        Cast cast = ACTIVE.get();
        return cast != null && cast.skill() == DISMANTLE;
    }

    /** Extra soul damage on a real, successful native Cleave hit. No second damage event,
     *  no invulnerability reset, no bypass of canceled/blocked hits. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onSoulCut(LivingDamageEvent event) {
        Cast cast = ACTIVE.get();
        if (cast == null || cast.skill() != SOUL_CUTTING_DISMANTLE || event.isCanceled()
                || event.getAmount() <= 0F || event.getSource().getEntity() != cast.player()) return;
        ServerPlayer player = cast.player();
        LivingEntity target = event.getEntity();
        if (target == player || !target.isAlive() || target.level() != player.level()
                || VesselGhostState.hidden(target)
                || target.hasEffect(JujutsucraftModMobEffects.INFINITY_EFFECT.get())
                || player.hasEffect(JujutsucraftModMobEffects.DOMAIN_AMPLIFICATION.get())) return;
        // Soul damage is contact-range only, including when crouched Cleave hits an area.
        if (player.distanceToSqr(target) > 36D) return;
        CompoundTag hits = player.getPersistentData().getCompound(SOUL_TARGETS);
        String key = target.getStringUUID();
        if (hits.getBoolean(key)) return;
        float bonus = SoulAwareness.calculateDamage(player, target) * SOUL_DAMAGE_SCALE;
        if (!Float.isFinite(bonus) || bonus <= 0F) return;
        hits.putBoolean(key, true);
        player.getPersistentData().put(SOUL_TARGETS, hits);
        event.setAmount(event.getAmount() + bonus);
    }
}
