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
import net.mcreator.jujutsucraft.procedures.AIActiveProcedure;
import net.mcreator.jujutsucraft.procedures.LogicAttackTargetProcedure;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Comparator;
import java.util.UUID;

/** Stage 5A: physical combat, Shrine, shared-resource RCT and defense. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class VesselCombatAI {
    private static final double SEARCH_RANGE = 200.0D;
    private static final TagKey<EntityType<?>> NOT_LIVING = TagKey.create(
            Registries.ENTITY_TYPE, new ResourceLocation("forge", "not_living"));
    private static final TagKey<EntityType<?>> RANGED_AMMO = TagKey.create(
            Registries.ENTITY_TYPE, new ResourceLocation("forge", "ranged_ammo"));

    private final VesselBodyEntity body;
    private int nextSearch;
    private UUID lastTarget;

    public VesselCombatAI(VesselBodyEntity body) { this.body = body; }

    public static MeleeAttackGoal pursuit(VesselBodyEntity body) {
        return new MeleeAttackGoal(body, 1.2D, true) {
            @Override protected double getAttackReachSqr(LivingEntity target) { return 0.0D; }
            @Override protected void checkAndPerformAttack(LivingEntity target, double distance) {
                // JC procedures perform the hits, not vanilla melee.
            }
            @Override public boolean canUse() {
                return body.getTarget() != null && super.canUse()
                        && LogicAttackTargetProcedure.execute(body);
            }
        };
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
        identity.putBoolean("jjkChara", true);
        identity.putBoolean("UseCursedTechnique", true);
        identity.putBoolean("CurseUser", true);
        identity.putBoolean("JujutsuSorcerer", false);
        identity.putBoolean("CursedSpirit", false);

        // Modest possession durability: 100 HP at one finger, 160 HP at twenty.
        // Never reduce the owner's existing max health or copy NPC boss health.
        body.getAttribute(Attributes.MAX_HEALTH)
                .setBaseValue(Math.max(100.0D + 60.0D * progress, player.getMaxHealth()));
        body.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(1.0D);
        body.getAttribute(Attributes.ARMOR).setBaseValue(Math.min(30.0D, level + 4.0D));
        body.getAttribute(Attributes.ARMOR_TOUGHNESS).setBaseValue(0.0D);
        body.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(0.05D + 0.45D * progress);
        body.getAttribute(Attributes.ATTACK_KNOCKBACK).setBaseValue(0.05D + 0.45D * progress);
        body.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.28D + 0.02D * progress);
        body.getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(SEARCH_RANGE);

        body.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST,
                -1, strengthAmp, false, false));
        body.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE,
                -1, 3, false, false));
        body.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE,
                -1, 0, false, false));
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
        return owner != null && owner.isAlive() && VesselPossession.ownsBody(owner, body)
                && owner.level() == body.level() && VesselPossession.isActive(owner) ? owner : null;
    }

    private static boolean allowsPvp(ServerPlayer owner, Player other) {
        return other != owner && !VesselGhostState.hidden(other) && !other.isCreative() && !other.isSpectator()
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

    /** Target policy stays separate from navigation and native decision ticking. */
    private LivingEntity updateTarget(ServerPlayer owner) {
        LivingEntity current = body.getTarget();
        if (!validTarget(owner, current, SEARCH_RANGE)) {
            if (current != null) body.setTarget(null);
            current = null;
            body.getPersistentData().putString("TARGET_UUID", "");
            if (lastTarget != null) nextSearch = 0;
            if (body.tickCount >= nextSearch) {
                nextSearch = body.tickCount + 10;
                LivingEntity attacker = body.getLastHurtByMob();
                if (validTarget(owner, attacker, SEARCH_RANGE)) current = attacker;
                else current = body.level().getEntitiesOfClass(LivingEntity.class,
                        body.getBoundingBox().inflate(SEARCH_RANGE),
                        e -> validTarget(owner, e, SEARCH_RANGE)).stream()
                        .min(Comparator.<LivingEntity>comparingInt(e -> e instanceof Monster ? 0 : 1)
                                .thenComparingDouble(e -> body.distanceToSqr(e))).orElse(null);
                if (current != null) body.setTarget(current);
                current = body.getTarget();
            }
        }
        UUID id = current == null ? null : current.getUUID();
        if (!java.util.Objects.equals(lastTarget, id)) {
            body.getPersistentData().putDouble("cnt_target", 0.0D);
            body.getPersistentData().putDouble("cnt_x", 0.0D);
            lastTarget = id;
        }
        return current;
    }

    /** Run once per server aiStep, independent of the movement goal. */
    public void tick() {
        ServerPlayer owner = activeOwner();
        if (owner == null || !body.isAlive()) return;
        LivingEntity target = updateTarget(owner);
        VesselShrineAI.observeJogoMeteor(body, target);
        VesselShrineAI.observeDomainRequest(body, owner, target);
        CompoundTag data = body.getPersistentData();
        // JC's EntityActiveProcedure already increments cnt_target.
        // Do not grant native RCT/HWB/DA tags; paid adapters handle them.
        if (!VesselDefenseAI.isBasketActive(body)
                && !body.hasEffect(JujutsucraftModMobEffects.STUN.get())) {
            AIActiveProcedure.execute(body.level(), body.getX(), body.getY(), body.getZ(), body);
            VesselDefenseAI.observeNativeGuard(body, target);
        }
        if (body.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get())) {
            if (target != null && data.getDouble("cnt_target") > 6.0D)
                data.putDouble("cnt_x", data.getDouble("cnt_x") + 1.0D);
            return;
        }
        if (data.getDouble("skill") != 0.0D) {
            if ((int)data.getDouble("skill") == VesselShrineAI.DIVINE_FLAME)
                VesselShrineAI.discardHeldFlame(body);
            data.putDouble("skill", 0.0D);
            data.putBoolean("PRESS_Z", false);
            ResetCounterProcedure.execute(body);
        }
        VesselShrineAI.observeIdleDomainRequest(body, owner, target);
        // The previous effect may have ended during this tick, after the healing adapter ran.
        // Give RCT the next pre-effect tick instead of starting another attack immediately.
        if (VesselShrineAI.prioritizeHealing(body, owner)) {
            body.getNavigation().stop();
            body.setSprinting(false);
            return;
        }
        // A queued domain must not compete with the normal 11-tick attack selector.
        // For a closed arena, VesselDomainClash.tick handles the actual challenge.
        if (VesselShrineAI.isPreparingDomain(body, owner)) {
            if (body.hasEffect(JujutsucraftModMobEffects.STUN.get())
                    || body.hasEffect(JujutsucraftModMobEffects.REVERSE_CURSED_TECHNIQUE.get())) return;
            VesselDefenseAI.stopAmplification(body);
            if (target != null && target.isAlive()) {
                RotateEntityProcedure.execute(target.getX(), target.getY() + target.getBbHeight() * 0.5D,
                        target.getZ(), body);
                if (VesselShrineAI.tryOpenDomain(body, target, GetDistanceProcedure.execute(body))) {
                    data.putDouble("cnt_x", 0.0D);
                }
            }
            return;
        }
        if (target == null || !target.isAlive() || data.getDouble("cnt_target") <= 6.0D) {
            data.putDouble("cnt_x", 0.0D);
            return;
        }
        data.putDouble("cnt_x", data.getDouble("cnt_x") + 1.0D);
        if (data.getDouble("cnt_x") <= 10.0D
                || body.hasEffect(JujutsucraftModMobEffects.STUN.get())
                || VesselDefenseAI.isBasketActive(body)
                || body.hasEffect(JujutsucraftModMobEffects.REVERSE_CURSED_TECHNIQUE.get())) return;
        data.putDouble("cnt_x", 0.0D);
        double distance = GetDistanceProcedure.execute(body);
        RotateEntityProcedure.execute(target.getX(), target.getY() + target.getBbHeight() * 0.5D,
                target.getZ(), body);
        if (VesselShrineAI.tryOpenDomain(body, target, distance)) return;
        // Native Sukuna waits for Meteor before responding with Furnace. Keep our resource gates.
        if (VesselShrineAI.hasJogoResponse(body, target)) {
            if (VesselShrineAI.tryCast(body, target, distance)) return;
            // Do not freeze indefinitely when Furnace is unavailable or Jogo is out of range.
            if (target.getPersistentData().getDouble("skill") == 415.0D) return;
            CalculateAttackProcedure.execute(body.level(), body);
            int physical = (int) data.getDouble("skill");
            if (physical >= 4200 && physical <= 4206) body.setPossessionSkill(physical);
            return;
        }
        if (VesselKamutokeAI.tryUse(body, owner, target, distance)) return;
        if (VesselShrineAI.tryCast(body, target, distance)) return;
        CalculateAttackProcedure.execute(body.level(), body);
        int skill = (int) data.getDouble("skill");
        if (skill >= 4200 && skill <= 4206) body.setPossessionSkill(skill);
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
        if (source instanceof VesselBodyEntity body && !permitsDomainTarget(body, target)) {
            event.setNewTarget(null);
            return;
        }
        if (target instanceof VesselBodyEntity && isSukuna(source)) event.setNewTarget(null);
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
