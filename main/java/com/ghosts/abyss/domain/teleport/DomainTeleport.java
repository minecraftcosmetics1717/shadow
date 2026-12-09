package com.ghosts.abyss.domain.teleport;

import com.ghosts.abyss.Abyss;
import com.ghosts.abyss.client.XaeroMinimapBridge;

import com.ghosts.abyss.domain.sync.DomainPlayerSync;
import com.ghosts.abyss.domain.clash.RefinementPoints;
import com.ghosts.abyss.domain.core.DomainDimension;
import com.ghosts.abyss.domain.core.DomainEvents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

import net.minecraftforge.common.util.ITeleporter;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.UUID;
import java.util.function.Function;

public class DomainTeleport {

    private static final ResourceLocation JC_DOMAIN_EFFECT_ID =
            new ResourceLocation("jujutsucraft", "domain_expansion");

    static boolean isFinite(Vec3 pos) {
        return pos != null && Double.isFinite(pos.x)
                && Double.isFinite(pos.y) && Double.isFinite(pos.z);
    }

    public static void sendToArena(
            LivingEntity entity,
            ServerLevel domainLevel,
            net.minecraft.core.BlockPos arenaCenter) {
        sendToArenaAt(
                entity,
                domainLevel,
                arenaCenter.getX() + 0.5,
                arenaCenter.getY() + 1.1,
                arenaCenter.getZ() + 0.5);
    }

    public static void sendToArenaAt(
            LivingEntity entity,
            ServerLevel domainLevel,
            double x,
            double y,
            double z) {
        teleport(entity, domainLevel, x, y, z);
    }

    public static LivingEntity sendBack(
            LivingEntity entity,
            ServerLevel returnLevel,
            Vec3 pos) {
        if (!isFinite(pos)) return null;
        LivingEntity returned = teleport(
                entity,
                returnLevel,
                pos.x, pos.y, pos.z);


        if (returned instanceof ServerPlayer player) {
            XaeroMinimapBridge.applyTo(player);

            player.server.execute(() -> {
                if (!player.isAlive()) return;

                XaeroMinimapBridge.applyTo(player);
                RefinementPoints.sync(player);

                boolean unlocked = player.getPersistentData()
                        .getBoolean("minimap_unlocked");

                boolean enabled = player.getPersistentData()
                        .getBoolean("minimap_enabled");

                com.ghosts.abyss.network.ModNetwork.CHANNEL.send(
                        net.minecraftforge.network.PacketDistributor.PLAYER
                                .with(() -> player),
                        new com.ghosts.abyss.network.PacketSyncMinimapState(
                                unlocked,
                                enabled));
            });
        }
        return returned;
    }

    public static LivingEntity teleport(
            LivingEntity entity,
            ServerLevel dest,
            double x, double y, double z) {
        if (entity == null || dest == null) return null;

        // changeDimension copies the old entity through NBT before applying its
        // destination. Validate both positions before setting transfer flags.
        if (!isFinite(entity.position()) || !Double.isFinite(x)
                || !Double.isFinite(y) || !Double.isFinite(z)
                || !Float.isFinite(entity.getYRot()) || !Float.isFinite(entity.getXRot())) {
            Abyss.LOGGER.warn("[Abyss Domain Teleport] Rejected invalid transfer: entity={} pos={} destination=({}, {}, {})",
                    entity.getUUID(), entity.position(), x, y, z);
            return null;
        }

        // Keep ordinary momentum; repair only non-finite velocity before NBT is copied.
        if (!isFinite(entity.getDeltaMovement())) {
            Abyss.LOGGER.warn("[Abyss Domain Teleport] Reset invalid momentum: entity={}", entity.getUUID());
            entity.setDeltaMovement(Vec3.ZERO);
        }

        MobEffect jcDomain =
                ForgeRegistries.MOB_EFFECTS.getValue(JC_DOMAIN_EFFECT_ID);

        MobEffectInstance existingJcEffect =
                jcDomain == null ? null : entity.getEffect(jcDomain);

        boolean wasDomainCaster = existingJcEffect != null;

        int remainingDomainTime = existingJcEffect == null
                ? DomainEvents.DOMAIN_DURATION_TICKS
                : existingJcEffect.getDuration();

        int domainAmplifier = existingJcEffect == null
                ? 1
                : existingJcEffect.getAmplifier();

        boolean enteringDomain =
                dest.dimension().equals(DomainDimension.ID);

        if (entity instanceof ServerPlayer player) {
            double refinement = player.getPersistentData()
                    .getDouble(RefinementPoints.KEY_SPENT);

            double available = player.getPersistentData()
                    .getDouble(RefinementPoints.KEY_AVAILABLE);

            player.teleportTo(
                    dest,
                    x, y, z,
                    player.getYRot(),
                    player.getXRot());

// Schedule Minecraft's movement-tracking reset
// after the dimension transfer.
            DomainPlayerSync.schedule(player, dest);
            player.getPersistentData()
                    .putDouble(RefinementPoints.KEY_SPENT, refinement);

            player.getPersistentData()
                    .putDouble(RefinementPoints.KEY_AVAILABLE, available);

            XaeroMinimapBridge.applyTo(player);
            RefinementPoints.sync(player);

            restoreCasterEffects(
                    player,
                    jcDomain,
                    enteringDomain,
                    wasDomainCaster,
                    remainingDomainTime,
                    domainAmplifier);

            return player;
        }

        if (entity.level() == dest) {
            entity.moveTo(
                    x, y, z,
                    entity.getYRot(),
                    entity.getXRot());

            restoreCasterEffects(
                    entity,
                    jcDomain,
                    enteringDomain,
                    wasDomainCaster,
                    remainingDomainTime,
                    domainAmplifier);

            return entity;
        }

        CompoundTag persistCopy = entity.getPersistentData().copy();

        float health = entity.getHealth();
        float yRot = entity.getYRot();
        float xRot = entity.getXRot();
        UUID id = entity.getUUID();

        if (entity instanceof Mob mob) {
            mob.getNavigation().stop();
        }

        entity.getPersistentData()
                .putBoolean("abyss_domain_transferring", true);

        Entity moved = entity.changeDimension(dest, new ITeleporter() {

            @Override
            public Entity placeEntity(
                    Entity e,
                    ServerLevel current,
                    ServerLevel destination,
                    float yaw,
                    Function<Boolean, Entity> repositionEntity) {
                Entity neu = repositionEntity.apply(false);

                if (neu != null) {
                    neu.moveTo(
                            x, y, z,
                            yaw,
                            e.getXRot());
                }

                return neu;
            }

            @Override
            public boolean isVanilla() {
                return false;
            }
        });

        LivingEntity result = null;

        if (moved instanceof LivingEntity livingMoved) {
            result = livingMoved;
        } else if (entity.isAlive()) {
            Entity copy = entity.getType().create(dest);

            if (copy instanceof LivingEntity livingCopy) {
                entity.discard();

                copy.restoreFrom(entity);
                copy.setUUID(id);
                copy.moveTo(x, y, z, yRot, xRot);

                livingCopy.getPersistentData().merge(persistCopy);
                livingCopy.setHealth(health);

                dest.addFreshEntity(copy);
                result = livingCopy;
            }
        }

        if (result != null) {
            result.getPersistentData().merge(persistCopy);

            result.getPersistentData()
                    .putBoolean("abyss_domain_transferring", true);

            result.getPersistentData().putBoolean(
                    "abyss_domain_handled",
                    persistCopy.getBoolean("abyss_domain_handled"));

            result.getPersistentData()
                    .putBoolean("Failed", false);

            result.getPersistentData()
                    .putBoolean("Cover", false);

            result.getPersistentData()
                    .putBoolean("DomainDefeated", false);

            restoreCasterEffects(
                    result,
                    jcDomain,
                    enteringDomain,
                    wasDomainCaster,
                    remainingDomainTime,
                    domainAmplifier);

            result.getPersistentData()
                    .putBoolean("abyss_domain_transferring", false);

        } else if (entity.isAlive()) {
            entity.getPersistentData()
                    .putBoolean("abyss_domain_transferring", false);
        }

        return result;
    }

    private static void restoreCasterEffects(
            LivingEntity entity,
            MobEffect jcDomain,
            boolean enteringDomain,
            boolean wasDomainCaster,
            int remainingTime,
            int amplifier) {
        // Only preserve an existing JC domain effect for an actual caster.
        // Do not give the effect to ordinary participants.
        if (!enteringDomain || !wasDomainCaster || jcDomain == null) {
            return;
        }

        if (!entity.hasEffect(jcDomain)) {
            entity.addEffect(new MobEffectInstance(
                    jcDomain,
                    Math.max(remainingTime, 1),
                    amplifier,
                    false,
                    false,
                    true
            ));
        }
    }
}
