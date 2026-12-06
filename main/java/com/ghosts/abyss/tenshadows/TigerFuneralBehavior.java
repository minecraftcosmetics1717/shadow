package com.ghosts.abyss.tenshadows;

import net.mcreator.jujutsucraft.entity.TigerFuneralEntity;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.procedures.LogicAttackProcedure;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import virtuoel.pehkui.api.ScaleType;
import virtuoel.pehkui.api.ScaleTypes;

import java.util.UUID;

/** Tiger-only scale and pursuit improvements; native attacks and summon state are untouched. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class TigerFuneralBehavior {
    public static final float MODEL_SCALE = 2.0F;
    public static final float HITBOX_SCALE = 2.0F;
    public static final double MOVEMENT_SPEED = 0.45D;
    public static final double FOLLOW_RANGE = 48.0D;
    public static final int TARGET_CHECK_INTERVAL = 10;
    private static final int OWNER_COMBAT_MEMORY = 100;
    private static final String CONFIG_KEY = "abyss_tiger_funeral_config";
    private static final int CONFIG_VERSION = 1;
    private static final TagKey<EntityType<?>> SHIKIGAMI = TagKey.create(Registries.ENTITY_TYPE,
            new ResourceLocation("jujutsucraft", "ten_shadows_technique"));
    private static final TagKey<EntityType<?>> NOT_LIVING = TagKey.create(Registries.ENTITY_TYPE,
            new ResourceLocation("forge", "not_living"));
    private static final TagKey<EntityType<?>> RANGED_AMMO = TagKey.create(Registries.ENTITY_TYPE,
            new ResourceLocation("forge", "ranged_ammo"));

    private TigerFuneralBehavior() {}

    /** Also migrates existing Tigers once, using a persistent version rather than a tick loop. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onJoin(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel)
                || !(event.getEntity() instanceof TigerFuneralEntity tiger)) return;
        tiger.setMaxUpStep(1.2F);
        if (tiger.getPersistentData().getInt(CONFIG_KEY) == CONFIG_VERSION) return;
        setScale(tiger, ScaleTypes.MODEL_HEIGHT, MODEL_SCALE);
        setScale(tiger, ScaleTypes.MODEL_WIDTH, MODEL_SCALE);
        setScale(tiger, ScaleTypes.HITBOX_HEIGHT, HITBOX_SCALE);
        setScale(tiger, ScaleTypes.HITBOX_WIDTH, HITBOX_SCALE);
        var speed = tiger.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.setBaseValue(MOVEMENT_SPEED);
        var range = tiger.getAttribute(Attributes.FOLLOW_RANGE);
        if (range != null) range.setBaseValue(FOLLOW_RANGE);
        tiger.getPersistentData().putInt(CONFIG_KEY, CONFIG_VERSION);
    }

    private static void setScale(Entity entity, ScaleType type, float scale) {
        var data = type.getScaleData(entity);
        data.setScale(scale);
        data.setPersistence(true);
    }

    private static boolean active(TigerFuneralEntity tiger) {
        var tag = tiger.getPersistentData();
        return tiger.isAlive() && !tiger.isRemoved() && !tag.getBoolean("flag_despawn")
                && !tag.getBoolean("Despawn") && !tag.getBoolean("domain_entity");
    }

    private static LivingEntity owner(ServerLevel level, TigerFuneralEntity tiger) {
        String id = tiger.getPersistentData().getString("OWNER_UUID");
        if (id.isEmpty()) return null;
        try {
            Entity entity = level.getEntity(UUID.fromString(id));
            if (entity instanceof LivingEntity living && living.isAlive() && !living.isSpectator()) return living;
        } catch (IllegalArgumentException ignored) { }
        return null;
    }

    private static boolean targetable(TigerFuneralEntity tiger, LivingEntity target) {
        return target != null && target != tiger && target.isAlive() && !target.isRemoved()
                && target.level() == tiger.level() && !target.isSpectator()
                && !(target instanceof Player player && player.isCreative())
                && !target.getType().is(NOT_LIVING) && !target.getType().is(RANGED_AMMO)
                && tiger.distanceToSqr(target) <= FOLLOW_RANGE * FOLLOW_RANGE
                && tiger.canAttack(target);
    }

    /** Preserve JC faction/PvP checks, with an explicit exception for the owner's own ritual opponent. */
    private static boolean eligible(TigerFuneralEntity tiger, LivingEntity owner, LivingEntity target) {
        if (!targetable(tiger, target) || target == owner || tiger.isAlliedTo(target)
                || owner.isAlliedTo(target)) return false;
        var tag = target.getPersistentData();
        if (tag.getBoolean("Despawn") || tag.getBoolean("flag_despawn")) return false;
        if (owner.getStringUUID().equals(tag.getString("OWNER_UUID"))) {
            if (!target.getType().is(SHIKIGAMI) || tag.getBoolean("Ambush")
                    || tag.getBoolean("domain_entity")) return false;
            if (!owner.getStringUUID().equals(tag.getString("TARGET_UUID"))
                    && !(target instanceof Mob mob && mob.getTarget() == owner)) return false;
        } else {
            double friend = owner.getPersistentData().getDouble("friend_num");
            if (friend != 0D && (friend == tag.getDouble("friend_num")
                    || friend == tag.getDouble("friend_num2"))) return false;
        }
        return LogicAttackProcedure.execute(tiger.level(), tiger, target);
    }

    private static LivingEntity choose(TigerFuneralEntity tiger, LivingEntity owner) {
        LivingEntity recent = owner.getLastHurtMob();
        if (owner.tickCount - owner.getLastHurtMobTimestamp() <= OWNER_COMBAT_MEMORY
                && eligible(tiger, owner, recent)) return recent;
        recent = owner.getLastHurtByMob();
        if (owner.tickCount - owner.getLastHurtByMobTimestamp() <= OWNER_COMBAT_MEMORY
                && eligible(tiger, owner, recent)) return recent;
        // NPC summoners also expose their active combat target through Mob#getTarget.
        if (owner instanceof Mob mob && eligible(tiger, owner, mob.getTarget())) return mob.getTarget();
        if (eligible(tiger, owner, tiger.getTarget())) return tiger.getTarget();
        // Keep a valid JC-selected target even if the ordinary goal has not adopted it yet.
        if (tiger.level() instanceof ServerLevel level) {
            try {
                Entity remembered = level.getEntity(UUID.fromString(tiger.getPersistentData().getString("TARGET_UUID")));
                if (remembered instanceof LivingEntity living && eligible(tiger, owner, living)) return living;
            } catch (IllegalArgumentException ignored) { }
        }
        LivingEntity nearest = null;
        double best = FOLLOW_RANGE * FOLLOW_RANGE;
        for (LivingEntity candidate : tiger.level().getEntitiesOfClass(LivingEntity.class,
                tiger.getBoundingBox().inflate(FOLLOW_RANGE), entity -> entity instanceof Enemy
                        || entity instanceof Player || entity.getType().is(SHIKIGAMI)
                        || entity instanceof Mob mob && mob.getTarget() == owner)) {
            double distance = tiger.distanceToSqr(candidate);
            if (distance <= best && eligible(tiger, owner, candidate) && tiger.hasLineOfSight(candidate)) {
                best = distance;
                nearest = candidate;
            }
        }
        return nearest;
    }

    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof TigerFuneralEntity tiger)
                || !(tiger.level() instanceof ServerLevel level) || !active(tiger)) return;
        if (tiger.tickCount % TARGET_CHECK_INTERVAL != 0) return;
        // Do not change direction/targets mid-attack or during JC's immobilizing effects.
        if (tiger.getPersistentData().getDouble("skill") != 0D
                || tiger.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get())
                || tiger.hasEffect(JujutsucraftModMobEffects.STUN.get())) return;
        LivingEntity owner = owner(level, tiger);
        if (owner == null) return; // Unowned Tigers retain native target selection.
        LivingEntity target;
        if (!tiger.getPersistentData().getBoolean("Ambush")) {
            // Untamed ritual opponents must still target the summoner; do not adopt the summoner's enemies.
            if (!targetable(tiger, owner)) return;
            target = owner;
        } else {
            target = choose(tiger, owner);
        }
        LivingEntity previous = tiger.getTarget();
        if (target != previous) tiger.setTarget(target);
        // Respect other mods that cancel or replace a Forge target change.
        if (tiger.getTarget() != target) return;
        var tag = tiger.getPersistentData();
        tag.putString("TARGET_UUID", target == null ? "" : target.getStringUUID());
        if (target == null && previous != null) {
            tag.putDouble("cnt_target", 0D);
            tiger.getNavigation().stop();
        }
        // JC retains control over movement goals, pursuit, attack timing and damage.
    }
}
