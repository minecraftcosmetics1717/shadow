package com.ghosts.abyss.domain.surehit;

import net.mcreator.jujutsucraft.entity.RoundDeerEntity;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.procedures.LogicAttackProcedure;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/** Domain copies only. Reuse the sure-hit's arena list; native JC owns attacks. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ChimeraShikigamiBehavior {
    private static final int UPDATE_INTERVAL = 10;
    private static final double DOMAIN_FOLLOW_RANGE = 128D;
    private static final double DEER_FOLLOW_START = 4D;
    private static final double DEER_FOLLOW_STOP = 3D;
    private static final double DEER_FOLLOW_SPEED = 1.2D;
    private static final int OWNER_COMBAT_MEMORY = 100;
    private static final TagKey<EntityType<?>> NOT_LIVING = TagKey.create(Registries.ENTITY_TYPE,
            new ResourceLocation("forge", "not_living"));
    private static final TagKey<EntityType<?>> RANGED = TagKey.create(Registries.ENTITY_TYPE,
            new ResourceLocation("forge", "ranged_ammo"));

    private ChimeraShikigamiBehavior() {}

    public static boolean isCopy(LivingEntity entity) {
        var d = entity.getPersistentData();
        return d.getBoolean("abyss_chimera_summon") && d.getBoolean("domain_entity")
                && d.getBoolean("Ambush") && !d.getBoolean("Despawn") && !d.getBoolean("flag_despawn");
    }

    static boolean ownedCopy(LivingEntity entity, LivingEntity owner) {
        return isCopy(entity) && owner.getStringUUID().equals(entity.getPersistentData().getString("OWNER_UUID"));
    }

    static void configure(Mob summon) {
        if (summon instanceof RoundDeerEntity) return;
        var range = summon.getAttribute(Attributes.FOLLOW_RANGE);
        if (range != null && range.getBaseValue() < DOMAIN_FOLLOW_RANGE) range.setBaseValue(DOMAIN_FOLLOW_RANGE);
    }

    @SubscribeEvent
    public static void onDeerTarget(LivingChangeTargetEvent event) {
        // Prevent native hostile goals from pulling a domain support Deer away from its caster.
        // Ordinary Deer, ritual Deer, and clearing an existing target are unaffected.
        if (!event.getEntity().level().isClientSide() && event.getEntity() instanceof RoundDeerEntity deer
                && isCopy(deer) && event.getNewTarget() != null) event.setCanceled(true);
    }

    static void tick(ServerLevel level, LivingEntity owner, List<LivingEntity> arena) {
        if (level.getGameTime() % UPDATE_INTERVAL != 0L) return;
        List<LivingEntity> candidates = new ArrayList<>();
        for (LivingEntity e : arena) {
            if (candidate(owner, e)) candidates.add(e);
        }
        for (LivingEntity e : arena) {
            if (!(e instanceof Mob summon) || !ownedCopy(e, owner)) continue;
            var data = summon.getPersistentData();
            if (!data.getBoolean("jjkChara")) data.putBoolean("jjkChara", true);
            if (!data.contains("UseCursedTechnique")) data.putBoolean("UseCursedTechnique", true);
            configure(summon);
            if (summon instanceof RoundDeerEntity deer) {
                followDeer(deer, owner);
                continue;
            }
            if (summon.isVehicle() || summon.isPassenger()
                    || summon.getPersistentData().getDouble("skill") != 0D
                    || summon.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get())
                    || summon.hasEffect(JujutsucraftModMobEffects.STUN.get())) continue;
            LivingEntity target = choose(level, owner, summon, candidates);
            assign(summon, target);
        }
    }

    private static boolean candidate(LivingEntity owner, LivingEntity target) {
        if (target == owner || !target.isAlive() || target.isRemoved() || target.isSpectator()
                || target instanceof Player p && p.isCreative()
                || target.getType().is(NOT_LIVING) || target.getType().is(RANGED)
                || owner.isAlliedTo(target)) return false;
        var data = target.getPersistentData();
        if (data.getBoolean("Despawn") || data.getBoolean("flag_despawn")) return false;
        if (data.getBoolean("Ambush") && owner.getStringUUID().equals(data.getString("OWNER_UUID"))) return false;
        double friend = owner.getPersistentData().getDouble("friend_num");
        return friend == 0D || friend != data.getDouble("friend_num");
    }

    private static boolean eligible(ServerLevel level, Mob summon, LivingEntity target,
                                    List<LivingEntity> candidates) {
        return target != null && target != summon && candidates.contains(target)
                && !summon.isAlliedTo(target) && summon.canAttack(target)
                && LogicAttackProcedure.execute(level, summon, target);
    }

    private static LivingEntity choose(ServerLevel level, LivingEntity owner, Mob summon,
                                       List<LivingEntity> candidates) {
        // Keep a valid existing target, otherwise prefer the caster's recent opponent.
        LivingEntity current = summon.getTarget();
        if (eligible(level, summon, current, candidates)) return current;
        LivingEntity recent = owner.getLastHurtMob();
        if (owner.tickCount - owner.getLastHurtMobTimestamp() <= OWNER_COMBAT_MEMORY
                && eligible(level, summon, recent, candidates)) return recent;
        recent = owner.getLastHurtByMob();
        if (owner.tickCount - owner.getLastHurtByMobTimestamp() <= OWNER_COMBAT_MEMORY
                && eligible(level, summon, recent, candidates)) return recent;
        if (owner instanceof Mob mob && eligible(level, summon, mob.getTarget(), candidates)) return mob.getTarget();
        LivingEntity best = null;
        double distance = Double.POSITIVE_INFINITY;
        for (LivingEntity target : candidates) {
            double d = summon.distanceToSqr(target);
            if (d < distance && eligible(level, summon, target, candidates)) {
                best = target;
                distance = d;
            }
        }
        return best;
    }

    private static void assign(Mob summon, LivingEntity target) {
        LivingEntity before = summon.getTarget();
        if (before != target) summon.setTarget(target);
        if (summon.getTarget() != target) return; // Respect Forge target-change cancellation.
        var data = summon.getPersistentData();
        if (target == null) {
            data.putString("TARGET_UUID", "");
            data.putDouble("cnt_target", 0D);
            if (before != null) summon.getNavigation().stop();
        } else {
            boolean changed = !target.getStringUUID().equals(data.getString("TARGET_UUID"));
            data.putString("TARGET_UUID", target.getStringUUID());
            // JC's native attack and pursuit goals require cnt_target > 6.
            if (changed || data.getDouble("cnt_target") <= 6D) data.putDouble("cnt_target", 7D);
        }
    }

    private static void followDeer(RoundDeerEntity deer, LivingEntity owner) {
        if (deer.getTarget() != null) assign(deer, null);
        var data = deer.getPersistentData();
        data.putString("TARGET_UUID", "");
        data.putDouble("cnt_target", 0D);
        double distance = deer.distanceToSqr(owner);
        if (distance <= DEER_FOLLOW_STOP * DEER_FOLLOW_STOP) deer.getNavigation().stop();
        else if (distance > DEER_FOLLOW_START * DEER_FOLLOW_START
                || !deer.getNavigation().isDone()) {
            deer.getNavigation().moveTo(owner, DEER_FOLLOW_SPEED);
        }
    }
}
