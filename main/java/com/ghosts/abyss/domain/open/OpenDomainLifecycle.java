package com.ghosts.abyss.domain.open;

import com.ghosts.abyss.domain.core.DomainCooldown;
import com.ghosts.abyss.domain.core.*;
import com.ghosts.abyss.domain.decorations.SukunaDomainParticles;
import com.ghosts.abyss.vessel.VesselGhostState;

import com.ghosts.abyss.entity.VesselBodyEntity;
import com.ghosts.abyss.technique.TechniqueCooldownManager;
import com.ghosts.abyss.vessel.VesselPossession;
import net.mcreator.jujutsucraft.init.JujutsucraftModEntities;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.mcreator.jujutsucraft.procedures.BlockDestroyAllDirectionProcedure;
import net.mcreator.jujutsucraft.procedures.KeyChangeTechniqueOnKeyPressedProcedure;
import net.mcreator.jujutsucraft.procedures.RangeAttackProcedure;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import virtuoel.pehkui.api.ScaleTypes;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Shared open Malevolent Shrine lifecycle. Ordinary players retain their existing unlock rules. */
@Mod.EventBusSubscriber(modid = "abyss")
public final class OpenDomainLifecycle {
    public static final double RADIUS = 200.0D;
    private static final Map<UUID, Session> ACTIVE = new HashMap<>();
    private record Session(ResourceKey<Level> dimension, Vec3 center, UUID shrineId,
                           int endTick, LivingEntity caster, UUID controllerId) {
        boolean isVessel() { return caster instanceof VesselBodyEntity; }
    }
    private OpenDomainLifecycle() {}

    public static boolean isActive(UUID ownerId) { return ACTIVE.containsKey(ownerId); }

    private static void selectCancelDomain(ServerPlayer player) {
        player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).ifPresent(vars -> {
            vars.PlayerSelectCurseTechnique = 21.0D;
            vars.noChangeTechnique = true;
            vars.syncPlayerVariables(player);
            KeyChangeTechniqueOnKeyPressedProcedure.execute(player.serverLevel(), player.getX(), player.getY(), player.getZ(), player);
        });
    }

    private static void restoreDomainSelection(ServerPlayer player) {
        player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).ifPresent(vars -> {
            if (vars.PlayerSelectCurseTechnique != 21.0D) return;
            vars.PlayerSelectCurseTechnique = 20.0D;
            vars.noChangeTechnique = true;
            KeyChangeTechniqueOnKeyPressedProcedure.execute(player.serverLevel(), player.getX(), player.getY(), player.getZ(), player);
        });
    }

    private static double horizontalDistanceSquared(Vec3 a, Vec3 b) {
        double x = a.x - b.x, z = a.z - b.z;
        return x * x + z * z;
    }

    // Conservative Stage 5C initial-pass exclusion. This is not a clash simulation.
    private static boolean overlapsDomain(UUID self, ResourceKey<Level> dim, Vec3 center) {
        for (var entry : ACTIVE.entrySet()) {
            Session other = entry.getValue();
            if (!entry.getKey().equals(self) && dim.equals(other.dimension())
                    && horizontalDistanceSquared(center, other.center()) <= 4 * RADIUS * RADIUS) return true;
        }
        double limit = RADIUS + AbyssDomainCast.OVERWORLD_RADIUS;
        for (int slot = 0; slot < DomainDimension.MAX_SLOTS; slot++) {
            DomainInstance other = DomainInstanceManager.getBySlot(slot);
            if (other != null && dim.equals(other.returnDim)
                    && horizontalDistanceSquared(center, other.overworldCenter) <= limit * limit) return true;
        }
        return false;
    }

    public static boolean start(ServerPlayer player) {
        if (isActive(player.getUUID())) return true;
        if (!OpenDomain.shouldUseOpenDomain(player, 1.0D)) return false;
        return startInternal(player, player.getUUID());
    }

    /** Only an actual active possession may bypass the player's personal unlocks. */
    public static boolean canStartVessel(VesselBodyEntity body) {
        if (!(body.level() instanceof ServerLevel level) || !level.dimension().equals(Level.OVERWORLD)
                || !body.isAlive() || isActive(body.getUUID()) || DomainCooldown.cannotExpand(body)
                || DomainInstanceManager.getByOwner(body.getUUID()) != null) return false;
        ServerPlayer controller = body.vesselOwner().map(level.getServer().getPlayerList()::getPlayer).orElse(null);
        return controller != null && VesselPossession.ownsBody(controller, body)
                && controller.level() == level
                && !DomainCooldown.cannotExpand(controller)
                && TechniqueCooldownManager.getPostDomainRemainingTicks(controller) == 0
                && !overlapsDomain(body.getUUID(), level.dimension(), body.position());
    }

    public static boolean startVessel(VesselBodyEntity body) {
        if (!canStartVessel(body)) return false;
        return startInternal(body, body.vesselOwner().orElseThrow());
    }

    private static boolean startInternal(LivingEntity caster, UUID controllerId) {
        if (isActive(caster.getUUID())) return true;
        if (!(caster.level() instanceof ServerLevel level) || !level.dimension().equals(Level.OVERWORLD)
                || DomainCooldown.cannotExpand(caster)
                || DomainInstanceManager.getByOwner(caster.getUUID()) != null) return false;
        Vec3 center = caster.position();
        Entity shrine = JujutsucraftModEntities.ENTITY_MALEVOLENT_SHRINE.get().create(level);
        if (shrine == null) return false;
        Vec3 behind = Vec3.directionFromRotation(0.0F, caster.getYRot()).scale(-12.0D);
        BlockPos ground = BlockPos.containing(center.add(behind));
        for (int i = 0; i < 20; i++) {
            BlockPos below = ground.below();
            if (!level.getBlockState(below).isAir()) break;
            ground = below;
        }
        shrine.moveTo(ground.getX() + 0.5D, ground.getY(), ground.getZ() + 0.5D, caster.getYRot(), 0.0F);
        shrine.setInvulnerable(true);
        shrine.setNoGravity(true);
        ScaleTypes.BASE.getScaleData(shrine).setScale(2.0F);
        if (shrine instanceof Mob mob) mob.setNoAi(true);
        shrine.getPersistentData().putBoolean("abyss_sukuna_shrine", true);
        shrine.getPersistentData().putBoolean("abyss_open_shrine", true);
        shrine.getPersistentData().putUUID("abyss_decoration_owner", caster.getUUID());
        if (caster instanceof VesselBodyEntity) shrine.getPersistentData().putBoolean("abyss_vessel_open_shrine", true);
        if (!level.addFreshEntity(shrine)) return false;

        playSound(level, caster.blockPosition(), "wind_chime", 3.0F, 1.0F);
        playSound(level, caster.blockPosition(), "slow_motion_end", 3.0F, 1.0F);
        playSound(level, shrine.blockPosition(), "piano_horror", 3.0F, 0.75F);
        int endTick = level.getServer().getTickCount() + AbyssDomainCast.DURATION_TICKS;
        ACTIVE.put(caster.getUUID(), new Session(level.dimension(), center, shrine.getUUID(), endTick, caster, controllerId));
        var data = caster.getPersistentData();
        data.putDouble("dust_amount", 0.0D);
        data.putBoolean("abyss_open_domain_session", true);
        data.putBoolean("abyss_domain_active", true);
        data.putBoolean("abyss_domain_committed", true);
        data.putBoolean("abyss_domain_handled", true);
        data.putBoolean("abyss_domain_pending", false);
        data.putLong("abyss_domain_end_tick", endTick);
        data.putDouble("skill_domain", 1.0D);
        data.putDouble("x_pos_doma", center.x);
        data.putDouble("y_pos_doma", center.y);
        data.putDouble("z_pos_doma", center.z);
        data.putDouble("skill", 0.0D);
        data.putDouble("cnt3", 0.0D);
        caster.removeEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get());
        caster.addEffect(new MobEffectInstance(JujutsucraftModMobEffects.DOMAIN_EXPANSION.get(),
                AbyssDomainCast.DURATION_TICKS, 1, true, false, true));
        if (caster instanceof ServerPlayer player) selectCancelDomain(player);
        return true;
    }

    private static void playSound(ServerLevel level, BlockPos pos, String name, float volume, float pitch) {
        var sound = ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation("jujutsucraft", name));
        if (sound != null) level.playSound(null, pos, sound, SoundSource.NEUTRAL, volume, pitch);
    }

    public static void end(LivingEntity entity) {
        if (entity.level().isClientSide) return;
        Session session = ACTIVE.remove(entity.getUUID());
        if (session == null) return;
        MinecraftServer server = entity.getServer();
        if (server != null) removeShrine(server, session);
        entity.getPersistentData().putBoolean("abyss_open_domain_session", false);
        DomainLifecycle.clearCastState(entity);
        entity.getPersistentData().putDouble("dust_amount", 0.0D);
        entity.removeEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get());
        ServerPlayer controller = entity instanceof ServerPlayer p ? p : server == null ? null
                : server.getPlayerList().getPlayer(session.controllerId());
        if (controller != null) {
            controller.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).ifPresent(vars -> {
                if ("DUST".equals(vars.OVERLAY1)) {
                    vars.OVERLAY1 = "";
                    vars.OVERLAY2 = "";
                    vars.syncPlayerVariables(controller);
                }
            });
            if (entity instanceof ServerPlayer) restoreDomainSelection(controller);
            // The actual player owns cooldowns, even though the vessel cast the domain.
            TechniqueCooldownManager.startPostDomainCooldown(controller);
            if (controller.isAlive()) DomainCooldown.apply(controller);
        }
        if (entity != controller && entity.isAlive()) DomainCooldown.apply(entity);
        if (entity instanceof VesselBodyEntity body && body.possessionSkill() == 120) body.setPossessionSkill(105);
    }

    public static boolean endByOwnerId(MinecraftServer server, UUID ownerId) {
        Session session = ACTIVE.get(ownerId);
        if (session == null) return false;
        ServerPlayer player = server.getPlayerList().getPlayer(ownerId);
        end(player != null ? player : session.caster());
        return true;
    }

    private static void removeShrine(MinecraftServer server, Session session) {
        ServerLevel level = server.getLevel(session.dimension());
        if (level == null) return;
        Entity shrine = level.getEntity(session.shrineId());
        if (shrine != null) shrine.discard();
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        MinecraftServer server = event.getServer();
        int tick = server.getTickCount();
        for (var entry : new ArrayList<>(ACTIVE.entrySet())) {
            Session session = entry.getValue();
            // Removal from an effect event may occur during another session's tick.
            if (ACTIVE.get(entry.getKey()) != session) continue;
            ServerPlayer controller = server.getPlayerList().getPlayer(session.controllerId());
            LivingEntity caster = session.isVessel() ? session.caster() : controller;
            ServerLevel level = server.getLevel(session.dimension());
            if (caster == null || level == null || !caster.isAlive() || caster.isRemoved()
                    || caster.level() != level || tick >= session.endTick()) {
                endByOwnerId(server, entry.getKey());
                continue;
            }
            if (session.isVessel()) {
                VesselBodyEntity body = (VesselBodyEntity) caster;
                if (controller == null || !VesselPossession.ownsBody(controller, body)
                        || controller.level() != level
                        || level.getEntity(body.getUUID()) != body
                        || !body.hasEffect(JujutsucraftModMobEffects.DOMAIN_EXPANSION.get())
                        || overlapsDomain(body.getUUID(), level.dimension(), session.center())) {
                    end(body);
                    continue;
                }
            }
            prepareShrineTargets(level, caster, session);
            tickJcShrineAttacks(level, caster, session, controller);
            SukunaDomainParticles.tick(
                    level,
                    caster,
                    session.center(),
                    RADIUS);
        }
    }

    private static void prepareShrineTargets(ServerLevel level, LivingEntity owner, Session session) {
        Vec3 center = session.center();
        AABB area = new AABB(center.x - RADIUS, center.y - 15.0D, center.z - RADIUS,
                center.x + RADIUS, center.y + RADIUS - 15.0D, center.z + RADIUS);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area,
                e -> e.isAlive() && e != owner && !e.isSpectator() && !VesselGhostState.hidden(e))) {
            if (target.hasEffect(JujutsucraftModMobEffects.DOMAIN_EXPANSION.get())) continue;
            if (target.getPersistentData().getDouble("select") != 0.0D) continue;
            if (session.isVessel() && !com.ghosts.abyss.vessel.VesselCombatAI.permitsDomainTarget((VesselBodyEntity) owner, target)) continue;
            target.addEffect(new MobEffectInstance(JujutsucraftModMobEffects.NEUTRALIZATION.get(), 20, 11, false, false));
        }
    }

    private static void tickJcShrineAttacks(ServerLevel level, LivingEntity owner, Session session, ServerPlayer controller) {
        var data = owner.getPersistentData();
        Vec3 center = session.center();
        double span = RADIUS * 2.0D;
        // Preserve the original four JC slash calls and dust sampling. Restore attack
        // fields afterwards, so normal Shrine skills and RCT can run independently.
        String[] doubles = {"skill", "COOLDOWN_TICKS", "Damage", "Range", "effect", "effectConfirm",
                "knockback", "y_knockback", "BlockRange", "BlockDamage"};
        String[] flags = {"swing", "attack", "DomainAttack", "ExtinctionBlock", "noParticle", "noEffect"};
        double[] oldD = new double[doubles.length];
        boolean[] oldB = new boolean[flags.length];
        for (int i = 0; i < doubles.length; i++) oldD[i] = data.getDouble(doubles[i]);
        for (int i = 0; i < flags.length; i++) oldB[i] = data.getBoolean(flags[i]);
        try {
            data.putDouble("y_knockback", -0.1D);
            int remainingTicks = Math.max(0, session.endTick() - level.getServer().getTickCount());
            for (int i = 0; i < 4; i++) {
                double xSign = i % 2 == 0 ? 1.0D : -1.0D;
                double zSign = i % 4 <= 1 ? 1.0D : -1.0D;
                double x = center.x + span * 0.25D * xSign;
                double y = center.y + span * 0.25D - 15.0D;
                double z = center.z + span * 0.25D * zSign;
                data.putDouble("skill", remainingTicks % 2 == 1 ? 105.0D : 106.0D);
                data.putDouble("COOLDOWN_TICKS", remainingTicks % 2 == 1 ? 50.0D : 100.0D);
                data.putDouble("Damage", 10.5D + (remainingTicks % 10) * 0.1D);
                data.putDouble("Range", span * 0.5D);
                data.putDouble("effect", 1.0D);
                data.putDouble("effectConfirm", 1.0D);
                data.putDouble("knockback", 0.001D);
                data.putBoolean("swing", false);
                data.putBoolean("attack", false);
                data.putBoolean("DomainAttack", true);
                data.putBoolean("ExtinctionBlock", true);
                RangeAttackProcedure.execute(level, x, y, z, owner);
            }
            double dust = data.getDouble("dust_amount");
            if (dust <= 0.0D) dust = 1.0D;
            double attempts = 0.0D;
            for (int i = 0; i < 512; i++) {
                double angle = Math.toRadians(level.random.nextDouble() * 360.0D);
                double offset = span * 0.5D * (level.random.nextDouble() * 2.0D - 1.0D);
                double x = center.x + Math.sin(angle) * offset;
                double y = center.y + level.random.nextDouble() * span * 0.2D;
                double z = center.z + Math.cos(angle) * offset;
                BlockPos pos = BlockPos.containing(x, y, z);
                // Do not load distant terrain solely for a vessel's dust sampling.
                if (session.isVessel() && !level.hasChunkAt(pos)) continue;
                if (!level.isEmptyBlock(pos)) {
                    dust = Math.min(dust + 1.0D, 200.0D);
                    level.sendParticles(ParticleTypes.EXPLOSION, x, y, z, 2, 1.5D, 1.5D, 1.5D, 0.0D);
                    level.sendParticles(ParticleTypes.POOF, x, y, z, 2, 1.5D, 1.5D, 1.5D, 0.5D);
                    data.putBoolean("noParticle", true);
                    data.putBoolean("ExtinctionBlock", true);
                    data.putDouble("BlockRange", 16.0D);
                    data.putDouble("BlockDamage", 99.0D);
                    BlockDestroyAllDirectionProcedure.execute(level, x, Math.max(y, center.y + 8.0D), z, owner);
                    if (attempts < 32.0D || attempts / 512.0D < level.random.nextDouble()) break;
                }
                attempts++;
            }
            data.putDouble("dust_amount", dust);
            if (controller != null && owner.tickCount % 10 == 0) {
                int filled = Math.max(0, Math.min(10, (int) Math.round(dust / 200.0D * 10.0D)));
                StringBuilder meter = new StringBuilder("§l§4");
                for (int i = 0; i < 10; i++) {
                    if (i == filled) meter.append("§r§7");
                    meter.append("■");
                }
                String dustMeter = meter.toString();
                controller.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).ifPresent(vars -> {
                    vars.OVERLAY1 = "DUST";
                    vars.OVERLAY2 = dustMeter;
                    vars.syncPlayerVariables(controller);
                });
            }
        } finally {
            for (int i = 0; i < doubles.length; i++) data.putDouble(doubles[i], oldD[i]);
            for (int i = 0; i < flags.length; i++) data.putBoolean(flags[i], oldB[i]);
        }
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (!event.getEntity().level().isClientSide && isActive(event.getEntity().getUUID())) end(event.getEntity());
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && isActive(player.getUUID())) end(player);
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!isActive(player.getUUID()) && player.getPersistentData().getBoolean("abyss_open_domain_session")) {
            player.getPersistentData().putBoolean("abyss_open_domain_session", false);
            DomainLifecycle.clearCastState(player);
        }
    }

    /** A persisted decoration whose temporary vessel is gone must never survive restart/unload. */
    @SubscribeEvent
    public static void onShrineLoaded(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel) || !event.loadedFromDisk()) return;
        var data = event.getEntity().getPersistentData();
        if (data.getBoolean("abyss_vessel_open_shrine") && data.hasUUID("abyss_decoration_owner")
                && !isActive(data.getUUID("abyss_decoration_owner"))) event.setCanceled(true);
    }
}
