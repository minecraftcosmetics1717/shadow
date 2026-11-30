package com.ghosts.abyss.vessel;

import com.ghosts.abyss.Abyss;
import com.ghosts.abyss.domain.AbyssDomainCast;
import com.ghosts.abyss.domain.DomainDimension;
import com.ghosts.abyss.domain.DomainInstanceManager;
import com.ghosts.abyss.domain.OpenDomainLifecycle;
import com.ghosts.abyss.entity.VesselBodyEntity;
import com.ghosts.abyss.quest.QuestDimension;
import com.ghosts.abyss.grab.GrabManager;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.procedures.KeyResetTechniqueOnKeyPressedProcedure;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetCameraPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Stage 2A: a short test possession with a damageable, non-combat proxy and spectator camera. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class VesselPossession {
    // Short duration for testing the handoff. Final possession will use the real Sukuna effect timer.
    public static final int TEST_DURATION_TICKS = 400;
    private static final int CHARGE_TICKS = AbyssDomainCast.LONG_PRESS_MAX;
    private static final String RECOVERY = "abyss_possession_recovery";
    private static final Map<UUID, Session> ACTIVE = new HashMap<>();

    private static final class Session {
        final VesselBodyEntity body;
        final GameType oldMode;
        int elapsed;
        float lastHealth;
        Vec3 lastPos;
        float yaw, pitch;
        Session(VesselBodyEntity body, GameType oldMode) {
            this.body = body;
            this.oldMode = oldMode;
            snapshot();
        }
        void snapshot() {
            lastHealth = body.getHealth();
            lastPos = body.position();
            yaw = body.getYRot();
            pitch = body.getXRot();
        }
    }

    private VesselPossession() {}

    private static CompoundTag saved(ServerPlayer player) {
        CompoundTag root = player.getPersistentData();
        if (!root.contains(Player.PERSISTED_NBT_TAG, 10)) {
            root.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        }
        return root.getCompound(Player.PERSISTED_NBT_TAG);
    }

    public static boolean isActive(ServerPlayer player) { return ACTIVE.containsKey(player.getUUID()); }

    public static boolean rejectCamera(ServerPlayer player, Entity requested) {
        Session session = ACTIVE.get(player.getUUID());
        return session != null && requested != session.body;
    }

    /** Replaces native 2119 execution using the same long-press duration as Abyss domains. */
    public static void tickActivation(ServerPlayer player) {
        if (!VesselAwakening.isVessel(player) || VesselAwakening.fingerCount(player) <= 0
                || VesselAwakening.isAwakening(player) || isActive(player)) {
            VesselAwakening.clearCast(player);
            return;
        }
        if (!player.getPersistentData().getBoolean("PRESS_Z")) {
            player.displayClientMessage(Component.empty(), true);
            VesselAwakening.clearCast(player);
            return;
        }
        double count = player.getPersistentData().getDouble("cnt1") + 1;
        player.getPersistentData().putDouble("cnt1", count);
        if (count < CHARGE_TICKS) {
            int boxes = (int) Math.round((CHARGE_TICKS - count) * 0.25D);
            boxes = Math.max(0, Math.min(5, boxes));
            String block = "⬛".repeat(boxes);
            player.displayClientMessage(Component.literal(block + "Activate on Long Press" + block), true);
            return;
        }
        player.displayClientMessage(Component.empty(), true);
        VesselAwakening.clearCast(player);
        start(player);
    }

    private static void start(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator() || !VesselAwakening.isVessel(player)
                || VesselAwakening.fingerCount(player) <= 0 || isActive(player)
                || QuestDimension.isQuestWorld(player.level())
                || player.level().dimension().equals(DomainDimension.ID)
                || DomainInstanceManager.getByOwner(player.getUUID()) != null
                || OpenDomainLifecycle.isActive(player.getUUID())
                || GrabManager.isGrabbing(player) || GrabManager.isGrabbed(player)
                || player.isFallFlying() || player.isPassenger() || player.isSleeping()
                || player.hasEffect(JujutsucraftModMobEffects.DOMAIN_EXPANSION.get())) {
            player.displayClientMessage(Component.literal("You cannot begin possession here or right now."), true);
            return;
        }
        ServerLevel level = player.serverLevel();
        VesselBodyEntity body = VesselPossessionRegistry.BODY.get().create(level);
        if (body == null) return;
        body.setVesselOwner(player.getUUID());
        body.moveTo(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
        body.setYHeadRot(player.getYRot());
        body.setYBodyRot(player.getYRot());
        body.getAttribute(Attributes.MAX_HEALTH).setBaseValue(Math.max(1.0D, player.getMaxHealth()));
        body.setHealth(player.getHealth());
        // The original retains its items. Copying inventory/equipment to the body is deliberately avoided.
        // The real player occupies the same space until switching to spectator.
        // Check block collisions, not entity collisions with that player.
        if (level.getBlockCollisions(body, body.getBoundingBox()).iterator().hasNext()
                || !level.getWorldBorder().isWithinBounds(body.getBoundingBox())
                || !level.addFreshEntity(body)) {
            body.discard();
            player.displayClientMessage(Component.literal("There is not enough space for possession."), true);
            return;
        }
        Session session = new Session(body, player.gameMode.getGameModeForPlayer());
        writeRecovery(player, session);
        // Enter spectator before locking the camera (vanilla mode change may reset it).
        player.closeContainer();
        player.stopUsingItem();
        if (!player.setGameMode(GameType.SPECTATOR)) {
            body.discard();
            saved(player).remove(RECOVERY);
            return;
        }
        ACTIVE.put(player.getUUID(), session);
        // The server tick attaches the camera after the new entity has begun tracking.
        player.displayClientMessage(Component.literal(((TEST_DURATION_TICKS + 19) / 20) + "s"), true);
    }

    private static void writeRecovery(ServerPlayer player, Session session) {
        CompoundTag data = new CompoundTag();
        data.putString("mode", session.oldMode.getName());
        data.putFloat("health", session.lastHealth);
        saved(player).put(RECOVERY, data);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        Session session = ACTIVE.get(player.getUUID());
        if (session == null) return;
        VesselBodyEntity body = session.body;
        if (!player.isAlive() || player.level() != body.level() || !player.isSpectator()) {
            finish(player, session, false);
            return;
        }
        if (!body.isRemoved()) session.snapshot();
        if (!body.isAlive() || body.isRemoved()) {
            finish(player, session, session.lastHealth <= 0.0F);
            return;
        }
        if (!VesselAwakening.isVessel(player)) {
            finish(player, session, false);
            return;
        }
        if (++session.elapsed >= TEST_DURATION_TICKS) {
            finish(player, session, false);
            return;
        }
        player.setDeltaMovement(Vec3.ZERO);
        player.fallDistance = 0;
        if (player.getPersistentData().getDouble("skill") != 0 || player.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get())) {
            VesselAwakening.clearCast(player);
        }
        // Retry the vanilla camera packet while initial entity tracking settles.
        if (session.elapsed >= 2 && player.getCamera() != body) player.setCamera(body);
        if (session.elapsed == 5 || session.elapsed == 10 || session.elapsed == 20) {
            player.connection.send(new ClientboundSetCameraPacket(body));
        }
        writeRecovery(player, session);
        if (session.elapsed % 20 == 0) {
            player.displayClientMessage(Component.literal(
                    ((TEST_DURATION_TICKS - session.elapsed + 19) / 20) + "s"), true);
        }
    }

    private static void finish(ServerPlayer player, Session session, boolean bodyDied) {
        // Unlock the camera BEFORE calling vanilla mode/camera restoration.
        if (!ACTIVE.remove(player.getUUID(), session)) return;
        VesselBodyEntity body = session.body;
        if (!body.isRemoved()) session.snapshot();
        bodyDied |= session.lastHealth <= 0.0F;
        try {
            player.setCamera(player);
            player.setGameMode(session.oldMode);
            if (player.isAlive() && player.level() == body.level()) {
                player.connection.teleport(session.lastPos.x, session.lastPos.y, session.lastPos.z, session.yaw, session.pitch);
            }
            player.setDeltaMovement(Vec3.ZERO);
            player.fallDistance = 0;
            if (player.isAlive()) {
                if (bodyDied) {
                    player.displayClientMessage(Component.empty(), true);
                    player.kill();
                } else {
                    player.setHealth(Math.min(player.getMaxHealth(), Math.max(0.01F, session.lastHealth)));
                    VesselAwakening.clearCast(player);
                    KeyResetTechniqueOnKeyPressedProcedure.execute(player.serverLevel(), player.getX(), player.getY(), player.getZ(), player);
                    player.displayClientMessage(Component.empty(), true);
                }
            }
            saved(player).remove(RECOVERY);
        } catch (RuntimeException ex) {
            Abyss.LOGGER.error("Could not restore vessel {}", player.getUUID(), ex);
            // Keep the recovery record for next login if restoration failed.
        } finally {
            body.discard();
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || isActive(player)) return;
        if (!saved(player).contains(RECOVERY, 10)) return;
        CompoundTag recovery = saved(player).getCompound(RECOVERY);
        GameType oldMode = switch (recovery.getString("mode")) {
            case "creative" -> GameType.CREATIVE;
            case "adventure" -> GameType.ADVENTURE;
            default -> GameType.SURVIVAL;
        };
        player.setCamera(player);
        player.setGameMode(oldMode);
        float health = recovery.getFloat("health");
        saved(player).remove(RECOVERY);
        if (health <= 0.0F) player.kill();
        else player.setHealth(Math.min(player.getMaxHealth(), health));
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Session session = ACTIVE.get(player.getUUID());
        if (session != null) finish(player, session, false);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Session session = ACTIVE.get(player.getUUID());
            if (session != null) finish(player, session, false);
        }
    }
}
