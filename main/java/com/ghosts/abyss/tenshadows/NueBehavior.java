package com.ghosts.abyss.tenshadows;

import net.mcreator.jujutsucraft.entity.NueEntity;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.procedures.LogicAttackProcedure;
import net.mcreator.jujutsucraft.procedures.ResetCounterProcedure;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.UUID;

/** Nue attributes, owner combat assistance, and Giant Nue lightning validation. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class NueBehavior {
    public static final double FLIGHT_SPEED = .45D;
    public static final double MOVEMENT_SPEED = .45D;
    public static final double FOLLOW_RANGE = 48D;
    public static final double GIANT_ATTACK_RANGE = 64D;
    public static final int TARGET_CHECK_INTERVAL = 10;
    private static final int OWNER_COMBAT_MEMORY = 100;

    private NueBehavior() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onJoin(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel)
                || !(event.getEntity() instanceof NueEntity nue)) return;
        // One-time migration for a Nue saved during the removed custom tackle.
        var data = nue.getPersistentData();
        if (data.getBoolean("abyss_nue_tackle_active")) {
            data.remove("abyss_nue_tackle_active");
            if (data.getDouble("skill") == 1D) {
                ResetCounterProcedure.execute(nue);
                data.putDouble("skill", 0D);
                data.putBoolean("swing", false);
                nue.removeEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get());
                nue.setAnimation("empty");
                nue.getNavigation().stop();
                nue.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
            }
        }
        if (data.getBoolean("Giant")) return;
        // Set base values, never multiply existing values on reload.
        var flying = nue.getAttribute(Attributes.FLYING_SPEED);
        if (flying != null) flying.setBaseValue(FLIGHT_SPEED);
        var walking = nue.getAttribute(Attributes.MOVEMENT_SPEED);
        if (walking != null) walking.setBaseValue(MOVEMENT_SPEED);
        var range = nue.getAttribute(Attributes.FOLLOW_RANGE);
        if (range != null) range.setBaseValue(FOLLOW_RANGE);
    }

    public static Entity resolveOwner(ServerLevel level, NueEntity nue) {
        String id = nue.getPersistentData().getString("OWNER_UUID");
        if (id.isEmpty()) return null;
        try { return level.getEntity(UUID.fromString(id)); }
        catch (IllegalArgumentException ignored) { return null; }
    }

    private static boolean active(NueEntity nue) {
        var data = nue.getPersistentData();
        return nue.isAlive() && !nue.isRemoved() && !data.getBoolean("flag_despawn")
                && !data.getBoolean("Despawn");
    }

    private static boolean targetable(NueEntity nue, LivingEntity target, double range) {
        return target != null && target != nue && target.isAlive() && !target.isRemoved()
                && target.level() == nue.level() && !target.isSpectator()
                && !(target instanceof Player player && player.isCreative())
                && !target.getPersistentData().getBoolean("Despawn")
                && !target.getPersistentData().getBoolean("flag_despawn")
                && nue.distanceToSqr(target) <= range * range;
    }

    private static boolean ownerEnemy(NueEntity nue, LivingEntity owner, LivingEntity target) {
        double range = nue.getPersistentData().getBoolean("Giant") ? GIANT_ATTACK_RANGE : FOLLOW_RANGE;
        if (!targetable(nue, target, range) || target == owner || !nue.canAttack(target)
                || nue.isAlliedTo(target) || owner.isAlliedTo(target)) return false;
        var data = target.getPersistentData();
        if (owner.getStringUUID().equals(data.getString("OWNER_UUID"))) return false;
        double friend = owner.getPersistentData().getDouble("friend_num");
        if (friend != 0D && (friend == data.getDouble("friend_num")
                || friend == data.getDouble("friend_num2"))) return false;
        return LogicAttackProcedure.execute(nue.level(), nue, target);
    }

    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof NueEntity nue)
                || !(nue.level() instanceof ServerLevel level) || !active(nue)) return;
        var data = nue.getPersistentData();
        // Both variants assist their owner; leave rituals, domain summons and riding alone.
        if (!data.getBoolean("Ambush")
                || data.getBoolean("domain_entity") || nue.isVehicle() || nue.isPassenger()
                || nue.tickCount % TARGET_CHECK_INTERVAL != 0 || data.getDouble("skill") != 0D
                || nue.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get())
                || nue.hasEffect(JujutsucraftModMobEffects.STUN.get())) return;
        if (!(resolveOwner(level, nue) instanceof LivingEntity owner)
                || !owner.isAlive() || owner.isSpectator()) return;
        LivingEntity target = owner.getLastHurtMob();
        if (owner.tickCount - owner.getLastHurtMobTimestamp() > OWNER_COMBAT_MEMORY
                || !ownerEnemy(nue, owner, target)) {
            target = owner.getLastHurtByMob();
            if (owner.tickCount - owner.getLastHurtByMobTimestamp() > OWNER_COMBAT_MEMORY
                    || !ownerEnemy(nue, owner, target)) {
                target = owner instanceof Mob mob ? mob.getTarget() : null;
                if (!ownerEnemy(nue, owner, target)) return;
            }
        }
        if (nue.getTarget() != target) nue.setTarget(target);
        if (nue.getTarget() == target) data.putString("TARGET_UUID", target.getStringUUID());
    }

    public static boolean hasLightningTarget(NueEntity nue) {
        LivingEntity target = nue.getTarget();
        if (!active(nue) || !targetable(nue, target, GIANT_ATTACK_RANGE)) return false;
        if (nue.getPersistentData().getBoolean("Ambush")) {
            String owner = nue.getPersistentData().getString("OWNER_UUID");
            if (owner.equals(target.getStringUUID()) || nue.isAlliedTo(target)) return false;
        }
        return LogicAttackProcedure.execute(nue.level(), nue, target);
    }

    public static void cancelLightning(NueEntity nue) {
        var data = nue.getPersistentData();
        if (data.getDouble("skill") != 2D) return;
        ResetCounterProcedure.execute(nue);
        data.putDouble("skill", 0D);
        data.putDouble("cnt_x", 0D);
        data.putDouble("cnt_x2", 0D);
        data.putBoolean("swing", false);
        nue.removeEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get());
        // Preserve the existing combat cooldown; do not allow immediate recasts.
    }
}
