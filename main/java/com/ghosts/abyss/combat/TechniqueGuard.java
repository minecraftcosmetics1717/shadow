package com.ghosts.abyss.combat;

import com.ghosts.abyss.combat.chain.ChainController;
import com.ghosts.abyss.rct.CursedToolNullification;
import net.mcreator.jujutsucraft.entity.BlueEntity;
import net.mcreator.jujutsucraft.entity.RedEntity;
import net.mcreator.jujutsucraft.entity.ProjectileSlashEntity;
import net.mcreator.jujutsucraft.procedures.LogicAttackProcedure;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

/** The spear's active frontal guard cancels only explicitly supported small techniques. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class TechniqueGuard {
    public static final int RAPID_GRANITE_SKILL = 1207;
    private static final ResourceLocation SPEAR = new ResourceLocation("jujutsucraft", "inverted_spear_of_heaven");
    private static final String EXTINGUISHED = "abyss_spear_guard_extinguished";
    private TechniqueGuard() {}

    public static boolean guarding(ServerPlayer player) {
        var stack = player.getMainHandItem();
        return player.isAlive() && CombatProfiles.canGuard(player)
                && CombatManager.phase(player) == CombatManager.Phase.BLOCKING
                && (SPEAR.equals(ForgeRegistries.ITEMS.getKey(stack.getItem())) || ChainController.isCombined(stack));
    }

    private static boolean supported(Entity source) {
        if (source instanceof BlueEntity blue) return !blue.getEntityData().get(BlueEntity.DATA_flag_purple);
        if (source instanceof RedEntity red) return !red.getEntityData().get(RedEntity.DATA_flag_purple);
        // Mode 1 is the World Cutting Slash. Do not infer eligibility from damage type.
        return source instanceof ProjectileSlashEntity slash && slash.getEntityData().get(ProjectileSlashEntity.DATA_mode) == 0;
    }

    private static boolean alreadyExtinguished(Entity source) {
        return source != null && source.isRemoved() && source.getPersistentData().getBoolean(EXTINGUISHED);
    }

    private static boolean facing(ServerPlayer defender, Vec3 from, Vec3 travel) {
        Vec3 delta = from.subtract(defender.getBoundingBox().getCenter());
        Vec3 horizontal = new Vec3(delta.x, 0D, delta.z);
        // When the source is already within the body, use its incoming direction.
        if (horizontal.lengthSqr() < .04D) horizontal = new Vec3(-travel.x, 0D, -travel.z);
        if (horizontal.lengthSqr() < 1E-8D) return defender.getLookAngle().dot(delta) > 0D;
        return Vec3.directionFromRotation(0F, defender.getYRot()).dot(horizontal.normalize()) >= 0D;
    }

    private static boolean clear(ServerLevel level, Entity source, Vec3 from, ServerPlayer defender) {
        Vec3 to = defender.getBoundingBox().getCenter();
        return from.distanceToSqr(to) < 1E-8D || level.clip(new ClipContext(from, to,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, source)).getType() == HitResult.Type.MISS;
    }

    private static void feedback(ServerPlayer defender) {
        Vec3 point = defender.getEyePosition().add(0D, -.33D, 0D).add(defender.getLookAngle().scale(.7D));
        var level = defender.serverLevel();
        level.playSound(null, point.x, point.y, point.z, SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, .8F, 1.35F);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, point.x, point.y, point.z, 9, .13D, .13D, .13D, .10D);
    }

    private static boolean extinguish(ServerPlayer defender, Entity source) {
        if (alreadyExtinguished(source)) return true;
        if (source.isRemoved() || !supported(source)) return false;
        source.getPersistentData().putBoolean(EXTINGUISHED, true);
        if (source instanceof BlueEntity blue) CursedToolNullification.tryRemoveOrb(blue);
        else if (source instanceof RedEntity red) CursedToolNullification.tryRemoveOrb(red);
        if (!source.isRemoved()) source.discard();
        feedback(defender);
        return true;
    }

    /** The flight code already checked collision and JC's target rules. */
    public static boolean interceptRed(ServerPlayer defender, RedEntity red, Vec3 from, Vec3 direction) {
        if (!guarding(defender) || !facing(defender, from, direction)) return false;
        return extinguish(defender, red);
    }

    /** Called before native RangeAttack, so a successful interception prevents its damage and knockback. */
    public static boolean interceptNativeRange(ServerLevel level, Entity source, Vec3 center) {
        if (alreadyExtinguished(source)) return true;
        if (source == null || source.isRemoved() || !supported(source)) return false;
        var data = source.getPersistentData();
        double range = data.getDouble("Range");
        if (!Double.isFinite(range) || range <= 0D || data.getDouble("Damage") <= 0D) return false;
        // Same native search extent as RangeAttackProcedure, with frontal and wall checks.
        for (ServerPlayer defender : level.getEntitiesOfClass(ServerPlayer.class,
                new AABB(center, center).inflate(range * .5D), TechniqueGuard::guarding)) {
            if (!facing(defender, center, source.getDeltaMovement()) || !clear(level, source, center, defender)) continue;
            if (!LogicAttackProcedure.execute(level, source, defender)) continue;
            return extinguish(defender, source);
        }
        return false;
    }

    /** Each rapid beam is one independently aimed pulse; no cancellation of its owner's entire cast. */
    public static boolean interceptRapidBeam(ServerPlayer owner, Vec3 start, Vec3 end, double radius) {
        if (start.distanceToSqr(end) < 1E-8D) return false;
        var level = owner.serverLevel();
        Vec3 direction = end.subtract(start);
        ServerPlayer nearest = null;
        double best = Double.POSITIVE_INFINITY;
        for (ServerPlayer defender : level.getEntitiesOfClass(ServerPlayer.class,
                new AABB(start, end).inflate(radius), p -> p != owner && guarding(p))) {
            var box = defender.getBoundingBox().inflate(radius);
            Vec3 hit = box.contains(start) ? start : box.clip(start, end).orElse(null);
            if (hit == null || !facing(defender, start, direction) || !clear(level, owner, hit, defender)) continue;
            if (!LogicAttackProcedure.execute(level, owner, defender)) continue;
            double distance = start.distanceToSqr(hit);
            if (distance < best) { best = distance; nearest = defender; }
        }
        if (nearest == null) return false;
        feedback(nearest);
        return true;
    }

    /** Backup for native direct projectile damage paths that do not call RangeAttack. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onAttack(LivingAttackEvent event) {
        if (!(event.getEntity().level() instanceof ServerLevel) || event.getAmount() <= 0F) return;
        Entity source = event.getSource().getDirectEntity();
        if (source == null || !supported(source)) source = event.getSource().getEntity();
        if (source == null || !supported(source)) return;
        if (alreadyExtinguished(source)) { event.setCanceled(true); return; }
        if (!(event.getEntity() instanceof ServerPlayer defender) || !guarding(defender)) return;
        if (facing(defender, source.position(), source.getDeltaMovement()) && extinguish(defender, source)) {
            event.setCanceled(true);
        }
    }
}
