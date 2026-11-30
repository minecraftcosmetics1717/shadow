package com.ghosts.abyss.vessel;

import com.ghosts.abyss.entity.VesselBodyEntity;
import net.mcreator.jujutsucraft.init.JujutsucraftModGameRules;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.procedures.GetDistanceProcedure;
import net.mcreator.jujutsucraft.procedures.LogicAttackProcedure;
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
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.UUID;

/** Stage 3: physical combat only. No Shrine, boss effects, or player keybind calls. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class VesselCombatAI extends Goal {
    private static final int WEAK_ATTACK = 4200;
    private static final int STRONG_ATTACK = 4201;
    private static final int WEAK_COOLDOWN = 10;
    private static final int STRONG_COOLDOWN = 20;
    private static final double SEARCH_RANGE = 24.0D;
    private static final double MELEE_RANGE = 1.6D; // JC distance between bounding boxes
    private static final double CHASE_SPEED = 1.2D;
    private static final int MAX_ATTACK_TICKS = 100;
    private static final TagKey<EntityType<?>> NOT_LIVING = TagKey.create(
            Registries.ENTITY_TYPE, new ResourceLocation("forge", "not_living"));
    private static final TagKey<EntityType<?>> RANGED_AMMO = TagKey.create(
            Registries.ENTITY_TYPE, new ResourceLocation("forge", "ranged_ammo"));
    private static final TagKey<EntityType<?>> CURSED_SPIRIT = TagKey.create(
            Registries.ENTITY_TYPE, new ResourceLocation("minecraft", "cursedspirit"));
    private static final TagKey<EntityType<?>> CURSE_USER = TagKey.create(
            Registries.ENTITY_TYPE, new ResourceLocation("minecraft", "curseuser"));

    private final VesselBodyEntity body;
    private LivingEntity target;
    private int nextSearch;
    private int nextPath;
    private int attackTicks;
    private int lostSightTicks;
    private int nextAttack;

    public VesselCombatAI(VesselBodyEntity body) {
        this.body = body;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
    }

    /** Snapshot player stats without copying inventory or applying JC's boss buffs. */
    public static void inheritCombatStats(VesselBodyEntity body, ServerPlayer player) {
        int fingers = Math.max(1, VesselAwakening.fingerCount(player));

        // Inherit the player's existing attributes.
        copyAttribute(body, player, Attributes.ATTACK_DAMAGE, true);
        copyAttribute(body, player, Attributes.ARMOR, false);
        copyAttribute(body, player, Attributes.ARMOR_TOUGHNESS, false);
        copyAttribute(body, player, Attributes.KNOCKBACK_RESISTANCE, false);
        copyAttribute(body, player, Attributes.ATTACK_KNOCKBACK, false);

        // Sukuna's additional attributes.
        var damage = body.getAttribute(Attributes.ATTACK_DAMAGE);
        damage.setBaseValue(damage.getBaseValue() + 2.0D + fingers * 0.2D);

        var armor = body.getAttribute(Attributes.ARMOR);
        armor.setBaseValue(armor.getBaseValue() + 2.0D + fingers * 0.2D);

        var toughness = body.getAttribute(Attributes.ARMOR_TOUGHNESS);
        toughness.setBaseValue(toughness.getBaseValue() + 1 + fingers / 10);

        var knockback = body.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        knockback.setBaseValue(Math.min(1.0D,
                knockback.getBaseValue() + 0.1D + fingers * 0.01D));

        var speed = body.getAttribute(Attributes.MOVEMENT_SPEED);
        speed.setBaseValue(0.28D * (1.10D + fingers * 0.005D));

        // Enhanced Strength.
        MobEffectInstance strength = player.getEffect(MobEffects.DAMAGE_BOOST);
        int strengthAmp = strength == null ? -1 : strength.getAmplifier();

        body.addEffect(new MobEffectInstance(
                MobEffects.DAMAGE_BOOST,
                -1,
                strengthAmp + 2 + fingers / 5,
                false,
                false
        ));

        // Enhanced Resistance, without granting damage immunity.
        MobEffectInstance resistance = player.getEffect(MobEffects.DAMAGE_RESISTANCE);
        int resistanceAmp = resistance == null ? -1 : resistance.getAmplifier();

        body.addEffect(new MobEffectInstance(
                MobEffects.DAMAGE_RESISTANCE,
                -1,
                Math.max(resistanceAmp, Math.min(3, resistanceAmp + 1)),
                false,
                false
        ));

        // Preserve other relevant player effects.
        copyEffect(body, player, MobEffects.WEAKNESS);
        copyEffect(body, player, MobEffects.MOVEMENT_SPEED);
        copyEffect(body, player, MobEffects.MOVEMENT_SLOWDOWN);
        copyEffect(body, player,
                JujutsucraftModMobEffects.COOLDOWN_TIME_COMBAT.get());

        double friend = player.getPersistentData().getDouble("friend_num");
        if (friend != 0.0D) {
            body.getPersistentData().putDouble("friend_num", friend);
        }
    }

    private static void copyAttribute(VesselBodyEntity body, ServerPlayer player,
                                      Attribute attribute, boolean baseOnly) {
        AttributeInstance from = player.getAttribute(attribute);
        AttributeInstance to = body.getAttribute(attribute);
        if (from != null && to != null) {
            to.setBaseValue(baseOnly ? from.getBaseValue() : from.getValue());
        }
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

    private static boolean ownedBy(Entity entity, UUID owner) {
        if (owner.equals(entity.getUUID())) return true;
        if (entity instanceof VesselBodyEntity vessel && vessel.vesselOwner().filter(owner::equals).isPresent()) return true;
        return owner.toString().equals(entity.getPersistentData().getString("OWNER_UUID"));
    }

    private boolean validTarget(ServerPlayer owner, LivingEntity candidate, double range) {
        if (candidate == null || candidate == body || candidate == owner || !candidate.isAlive()
                || candidate.isRemoved() || candidate.isInvulnerable()
                || candidate.level() != body.level() || body.distanceToSqr(candidate) > range * range
                || candidate instanceof VesselBodyEntity || ownedBy(candidate, owner.getUUID())
                || body.isAlliedTo(candidate) || owner.isAlliedTo(candidate)
                || candidate.getType().is(NOT_LIVING) || candidate.getType().is(RANGED_AMMO)) return false;

        if (candidate instanceof Player other) {
            if (!allowsPvp(owner, other)) return false;
        } else {
            CompoundTag data = candidate.getPersistentData();
            boolean combatant = candidate instanceof Enemy || candidate == body.getLastHurtByMob()
                    || (candidate instanceof Mob mob && mob.getTarget() == body)
                    || data.getBoolean("CursedSpirit") || data.getBoolean("JujutsuSorcerer")
                    || data.getBoolean("CurseUser") || candidate.getType().is(CURSED_SPIRIT)
                    || candidate.getType().is(CURSE_USER);
            if (!combatant) return false;
        }
        return LogicAttackProcedure.execute(body.level(), body, candidate);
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
                    .stream().min(Comparator.comparingDouble(e -> body.distanceToSqr(e))).orElse(null);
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
    }

    private void setCombatTarget() {
        if (target == null) return;
        body.setTarget(target);
        body.getPersistentData().putString("TARGET_UUID", target.getUUID().toString());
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
        if (body.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get()) || data.getDouble("skill") != 0.0D) {
            body.getNavigation().stop();
            body.setSprinting(false);
            if (++attackTicks > MAX_ATTACK_TICKS || distance > 6.0D || lostSightTicks > 10) {
                cancelPhysicalAttack();
            }
            return;
        }
        attackTicks = 0;
        if (!visible || distance > MELEE_RANGE) {
            if (body.tickCount >= nextPath) {
                body.getNavigation().moveTo(target, CHASE_SPEED);
                nextPath = body.tickCount + 5;
            }
            body.setSprinting(visible && distance > 3.0D && !body.getNavigation().isDone());
            return;
        }
        body.getNavigation().stop();
        body.setSprinting(false);
        nextPath = 0;
        if (body.tickCount < nextAttack || !body.onGround()
                || body.hasEffect(JujutsucraftModMobEffects.COOLDOWN_TIME_COMBAT.get())) return;
        beginPhysicalAttack();
    }

    private void beginPhysicalAttack() {
        // The NPC physical dispatch is 4200/4201, not Shrine 105/106.
        // Let the native CURSED_TECHNIQUE effect execute the actual attack every tick.
        boolean strong = body.getRandom().nextInt(4) == 0;
        int skill = strong ? STRONG_ATTACK : WEAK_ATTACK;
        int cooldown = strong ? STRONG_COOLDOWN : WEAK_COOLDOWN;
        RotateEntityProcedure.execute(target.getX(), target.getY() + target.getBbHeight() * 0.5D,
                target.getZ(), body);
        ResetCounterProcedure.execute(body);
        CompoundTag data = body.getPersistentData();
        data.putDouble("skill", skill);
        data.putDouble("COOLDOWN_TICKS", cooldown);
        data.putBoolean("PRESS_Z", false);
        body.addEffect(new MobEffectInstance(JujutsucraftModMobEffects.COOLDOWN_TIME_COMBAT.get(),
                cooldown, 1, false, false));
        body.addEffect(new MobEffectInstance(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get(),
                MAX_ATTACK_TICKS, 0, false, false));
        nextAttack = body.tickCount + cooldown;
    }

    private void cancelPhysicalAttack() {
        double skill = body.getPersistentData().getDouble("skill");
        if (skill == WEAK_ATTACK || skill == STRONG_ATTACK ||
                (skill == 0.0D && body.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get()))) {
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

    /** JC punches use area damage; also enforce player protection on attributable hits. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingAttack(LivingAttackEvent event) {
        LivingEntity victim = event.getEntity();
        if (!(victim.level() instanceof ServerLevel level)) return;
        VesselBodyEntity vessel = sourceVessel(event.getSource().getEntity(), level);
        if (vessel == null) vessel = sourceVessel(event.getSource().getDirectEntity(), level);
        if (vessel == null) return;
        ServerPlayer owner = ownerOf(vessel);
        if (owner == null || !VesselPossession.isActive(owner) || victim instanceof VesselBodyEntity
                || ownedBy(victim, owner.getUUID()) || owner.isAlliedTo(victim)
                || (victim instanceof Player other && !allowsPvp(owner, other))) {
            event.setCanceled(true);
        }
    }
}
