package com.ghosts.abyss.vessel;

import com.ghosts.abyss.entity.VesselBodyEntity;
import net.mcreator.jujutsucraft.entity.SukunaEntity;
import net.mcreator.jujutsucraft.entity.SukunaFushiguroEntity;
import net.mcreator.jujutsucraft.entity.SukunaPerfectEntity;
import net.mcreator.jujutsucraft.init.JujutsucraftModGameRules;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.mcreator.jujutsucraft.procedures.GetDistanceProcedure;
import net.mcreator.jujutsucraft.procedures.CalculateAttackProcedure;
import net.mcreator.jujutsucraft.procedures.ResetCounterProcedure;
import net.mcreator.jujutsucraft.procedures.RotateEntityProcedure;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.UUID;

/** Stage 5A: physical combat, Shrine, shared-resource RCT and defense. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class VesselCombatAI extends Goal {
    private static final double SEARCH_RANGE = 24.0D;
    private static final double MELEE_RANGE = 1.6D; // JC distance between bounding boxes
    private static final double CHASE_SPEED = 1.2D;
    private static final int MAX_ATTACK_TICKS = 240;
    private static final TagKey<EntityType<?>> NOT_LIVING = TagKey.create(
            Registries.ENTITY_TYPE, new ResourceLocation("forge", "not_living"));
    private static final TagKey<EntityType<?>> RANGED_AMMO = TagKey.create(
            Registries.ENTITY_TYPE, new ResourceLocation("forge", "ranged_ammo"));

    private final VesselBodyEntity body;
    private LivingEntity target;
    private int nextSearch;
    private int nextPath;
    private int attackTicks;
    private int lostSightTicks;
    private int nextDecision;

    public VesselCombatAI(VesselBodyEntity body) {
        this.body = body;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
    }

    /** Native JC player-Sukuna power floor, capped at Fushiguro Sukuna's NPC strength. */
    public static void inheritCombatStats(VesselBodyEntity body, ServerPlayer player) {
        int fingers = Math.max(1, Math.min(20, VesselAwakening.fingerCount(player)));
        double progress = (fingers - 1) / 19.0D;

        var vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY)
                .orElse(null);
        double playerLevel = vars == null ? 1.0D : vars.PlayerLevel;
        // PlayerPhysicalAbilityProcedure: Yuji's level bonus, followed by Sukuna's floor.
        double yujiLevel = Math.max(playerLevel + 3.0D, playerLevel * 1.2D);
        double fingerLevel = fingers <= 10 ? 15 + fingers / 2
                : fingers < 20 ? 10 + fingers : 35;
        double level = Math.max(yujiLevel, fingerLevel) - 1.0D;
        int strengthAmp = Math.min(30, Math.max(0, (int) Math.round(level)));

        CompoundTag identity = body.getPersistentData();
        identity.putBoolean("CurseUser", true);
        identity.putBoolean("JujutsuSorcerer", false);
        identity.putBoolean("CursedSpirit", false);

        // Retain Abyss's custom health and movement scaling. Armor follows JC's
        // Yuji formula, capped at Fushiguro's 30. His native toughness is zero.
        body.getAttribute(Attributes.MAX_HEALTH).setBaseValue(60.0D + 790.0D * progress);
        body.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(1.0D);
        body.getAttribute(Attributes.ARMOR).setBaseValue(Math.min(30.0D, level + 4.0D));
        body.getAttribute(Attributes.ARMOR_TOUGHNESS).setBaseValue(0.0D);
        body.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(0.05D + 0.45D * progress);
        body.getAttribute(Attributes.ATTACK_KNOCKBACK).setBaseValue(0.05D + 0.45D * progress);
        body.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.28D + 0.02D * progress);
        body.getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(24.0D);

        body.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST,
                -1, strengthAmp, false, false));
        body.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE,
                -1, 3, false, false));
        body.addEffect(new MobEffectInstance(JujutsucraftModMobEffects.SUKUNA_EFFECT.get(),
                -1, fingers - 1, false, false));

        // Preserve physical cooldown, but do not inherit equipment, potion buffs,
        // or Yuji's faction friendship number.
        copyEffect(body, player, JujutsucraftModMobEffects.COOLDOWN_TIME_COMBAT.get());
    }

    private static void copyEffect(VesselBodyEntity body, ServerPlayer player, MobEffect effect) {
        MobEffectInstance instance = player.getEffect(effect);
        if (instance != null) body.addEffect(new MobEffectInstance(instance));
    }

    private static ServerPlayer ownerOf(VesselBodyEntity body) {
        if (!(body.level() instanceof ServerLevel level)) return null;
        return body.vesselOwner().map(level.getServer().getPlayerList()::getPlayer).orElse(null);
    }

    private ServerPlayer activeOwner() {
        ServerPlayer owner = ownerOf(body);
        return owner != null && owner.isAlive() && owner.isSpectator()
                && owner.level() == body.level() && VesselPossession.isActive(owner) ? owner : null;
    }

    private static boolean allowsPvp(ServerPlayer owner, Player other) {
        return other != owner && !other.isCreative() && !other.isSpectator()
                && owner.serverLevel().getGameRules().getBoolean(JujutsucraftModGameRules.JUJUTSUPVP)
                && owner.canHarmPlayer(other) && !owner.isAlliedTo(other);
    }

    private static boolean isSukuna(LivingEntity entity) {
        return entity instanceof VesselBodyEntity
                || entity instanceof SukunaEntity
                || entity instanceof SukunaFushiguroEntity
                || entity instanceof SukunaPerfectEntity
                || entity.hasEffect(JujutsucraftModMobEffects.SUKUNA_EFFECT.get());
    }

    /** Same PvP/faction exclusions for the vessel's domain neutralization. */
    public static boolean permitsDomainTarget(VesselBodyEntity body, LivingEntity target) {
        ServerPlayer owner = ownerOf(body);
        return owner != null && target != body && target != owner && !isSukuna(target)
                && !target.isInvulnerable() && !target.isSpectator()
                && !target.getType().is(RANGED_AMMO)
                && (!(target instanceof Player player) || allowsPvp(owner, player));
    }

    private boolean validTarget(ServerPlayer owner, LivingEntity candidate, double range) {
        if (candidate == null || candidate == body || candidate == owner
                || !candidate.isAlive() || candidate.isRemoved() || candidate.isInvulnerable()
                || candidate.level() != body.level()
                || body.distanceToSqr(candidate) > range * range
                || isSukuna(candidate)
                || candidate.getType().is(RANGED_AMMO)) return false;

        // JC incorrectly includes some real vanilla hostile mobs in not_living.
        // Still reject armor stands, decorative entities and attack entities.
        boolean vanillaHostile = candidate instanceof Enemy
                && EntityType.getKey(candidate.getType()).getNamespace().equals("minecraft");
        if (candidate.getType().is(NOT_LIVING) && !vanillaHostile) return false;

        if (candidate instanceof Player other) return allowsPvp(owner, other);

        // All other genuine living mobs qualify, including passive animals.
        // JC's native damage eligibility checks run during the actual attack.
        return true;
    }

    @Override public boolean canUse() {
        ServerPlayer owner = activeOwner();
        if (owner == null || body.tickCount < nextSearch) return false;
        nextSearch = body.tickCount + 10;
        LivingEntity attacker = body.getLastHurtByMob();
        if (validTarget(owner, attacker, SEARCH_RANGE) && body.getSensing().hasLineOfSight(attacker)) {
            target = attacker;
        } else {
            target = body.level().getEntitiesOfClass(LivingEntity.class,
                            body.getBoundingBox().inflate(SEARCH_RANGE),
                            e -> validTarget(owner, e, SEARCH_RANGE) && body.getSensing().hasLineOfSight(e))
                    .stream().min(Comparator.<LivingEntity>comparingInt(e -> e instanceof Monster ? 0 : 1)
                            .thenComparingDouble(e -> body.distanceToSqr(e))).orElse(null);
        }
        if (target == null) {
            body.setTarget(null);
            body.getPersistentData().putString("TARGET_UUID", "");
        }
        return target != null;
    }

    @Override public boolean canContinueToUse() {
        ServerPlayer owner = activeOwner();
        return owner != null && validTarget(owner, target, SEARCH_RANGE + 8.0D)
                && lostSightTicks < 60;
    }

    @Override public boolean requiresUpdateEveryTick() { return true; }

    @Override public void start() {
        setCombatTarget();
        attackTicks = 0;
        lostSightTicks = 0;
        nextPath = 0;
        nextDecision = 0;
    }

    private void setCombatTarget() {
        if (target == null) return;
        body.setTarget(target);
        if (body.getTarget() == target) {
            CompoundTag data = body.getPersistentData();
            data.putString("TARGET_UUID", target.getUUID().toString());
            // JC's attack checks recognize an established target above six ticks.
            data.putDouble("cnt_target", Math.max(7.0D, data.getDouble("cnt_target")));
        }
    }

    @Override public void tick() {
        if (target == null) return;
        // Other JC target handlers can run independently; restore our validated target.
        if (body.getTarget() != target) setCombatTarget();
        if (body.getTarget() != target) return;
        CompoundTag data = body.getPersistentData();
        data.putDouble("cnt_target", Math.min(12000.0D, data.getDouble("cnt_target") + 1.0D));
        boolean visible = body.getSensing().hasLineOfSight(target);
        lostSightTicks = visible ? 0 : lostSightTicks + 1;
        body.getLookControl().setLookAt(target, 30.0F, 30.0F);

        double distance = GetDistanceProcedure.execute(body);
        if (body.hasEffect(JujutsucraftModMobEffects.STUN.get())) {
            body.getNavigation().stop();
            body.setSprinting(false);
            cancelPhysicalAttack();
            return;
        }

        boolean executing = body.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get());
        double skill = data.getDouble("skill");
        if (executing || skill != 0.0D) {
            body.getNavigation().stop();
            body.setSprinting(false);
            // Native attacks include movement skills. Do not cancel them just for distance.
            if (!executing || ++attackTicks > MAX_ATTACK_TICKS) cancelPhysicalAttack();
            return;
        }
        attackTicks = 0;
        if (VesselDefenseAI.isBasketActive(body)
                || body.hasEffect(JujutsucraftModMobEffects.REVERSE_CURSED_TECHNIQUE.get())) {
            body.getNavigation().stop();
            body.setSprinting(false);
            return;
        }

        // Defense uses native JC procedures, but never calls the unrestricted boss AI.
        if (VesselDefenseAI.handleCombat(body, target, distance, visible)) return;

        // Native Sukuna reconsiders attacks after roughly ten ticks. CalculateAttackProcedure
        // selects physical skills 4200-4206 and applies JC's native cooldown and execution effect.
        // It does not run Shrine or the boss's automatic stat initialization.
        if (visible && body.onGround() && body.tickCount >= nextDecision) {
            nextDecision = body.tickCount + 10;
            RotateEntityProcedure.execute(target.getX(), target.getY() + target.getBbHeight() * 0.5D,
                    target.getZ(), body);
            if (VesselShrineAI.tryOpenDomain(body, target, distance)) return;
            if (VesselShrineAI.tryCast(body, target, distance)) return;
            CalculateAttackProcedure.execute(body.level(), body);
            int selected = (int) data.getDouble("skill");
            if (selected >= 4200 && selected <= 4206) body.setPossessionSkill(selected);
            if (data.getDouble("skill") != 0.0D
                    || body.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get())) {
                body.getNavigation().stop();
                body.setSprinting(false);
                return;
            }
        }

        if (!visible || distance > MELEE_RANGE) {
            if (body.tickCount >= nextPath) {
                body.getNavigation().moveTo(target, CHASE_SPEED);
                nextPath = body.tickCount + 5;
            }
            body.setSprinting(visible && distance > 3.0D && !body.getNavigation().isDone());
        } else {
            body.getNavigation().stop();
            body.setSprinting(false);
            nextPath = 0;
        }
    }

    private void cancelPhysicalAttack() {
        double skill = body.getPersistentData().getDouble("skill");
        if (skill == VesselShrineAI.DIVINE_FLAME
                && body.getPersistentData().getDouble("cnt1") <= 30.0D) {
            VesselShrineAI.discardHeldFlame(body);
        }
        if (VesselShrineAI.isShrineSkill((int) skill) || (skill >= 4200.0D && skill <= 4206.0D)
                || (skill == 0.0D && body.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get()))) {
            body.getPersistentData().putDouble("skill", 0.0D);
            body.getPersistentData().putBoolean("PRESS_Z", false);
            body.removeEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get());
            ResetCounterProcedure.execute(body);
        }
        attackTicks = 0;
    }

    @Override public void stop() {
        cancelPhysicalAttack();
        body.getNavigation().stop();
        body.setSprinting(false);
        body.setTarget(null);
        body.getPersistentData().putString("TARGET_UUID", "");
        body.getPersistentData().putDouble("cnt_target", 0.0D);
        target = null;
    }

    /** Resolve JC attack entities back to their vessel when possible. */
    private static VesselBodyEntity sourceVessel(Entity source, ServerLevel level) {
        for (int i = 0; source != null && i < 5; i++) {
            if (source instanceof VesselBodyEntity vessel) return vessel;
            String owner = source.getPersistentData().getString("OWNER_UUID");
            if (owner.isEmpty()) return null;
            try { source = level.getEntity(UUID.fromString(owner)); }
            catch (IllegalArgumentException ex) { return null; }
        }
        return null;
    }

    /** Other Sukunas must not acquire the possessed body as a target either. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onChangeTarget(LivingChangeTargetEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        LivingEntity source = event.getEntity();
        LivingEntity target = event.getNewTarget();
        if (target == null) return;
        if ((source instanceof VesselBodyEntity && isSukuna(target))
                || (target instanceof VesselBodyEntity && isSukuna(source))) {
            event.setNewTarget(null);
        }
    }

    /** JC punches use area damage; also enforce player protection on attributable hits. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingAttack(LivingAttackEvent event) {
        LivingEntity victim = event.getEntity();
        if (!(victim.level() instanceof ServerLevel level)) return;
        VesselBodyEntity vessel = sourceVessel(event.getSource().getEntity(), level);
        if (vessel == null) vessel = sourceVessel(event.getSource().getDirectEntity(), level);
        if (vessel == null) {
            if (victim instanceof VesselBodyEntity) {
                Entity attacker = event.getSource().getEntity();
                if (attacker instanceof LivingEntity living && isSukuna(living)) event.setCanceled(true);
            }
            return;
        }
        ServerPlayer owner = ownerOf(vessel);
        if (owner == null || !VesselPossession.isActive(owner) || isSukuna(victim)
                || victim == owner
                || (victim instanceof Player other && !allowsPvp(owner, other))) {
            event.setCanceled(true);
        }
    }
}
