package com.ghosts.abyss.vessel;

import com.ghosts.abyss.Abyss;
import com.ghosts.abyss.domain.core.AbyssDomainCast;
import com.ghosts.abyss.domain.core.DomainDimension;
import com.ghosts.abyss.domain.core.DomainInstanceManager;
import com.ghosts.abyss.domain.core.DomainLifecycle;
import com.ghosts.abyss.domain.core.DomainCooldown;
import com.ghosts.abyss.domain.open.OpenDomainLifecycle;
import com.ghosts.abyss.entity.VesselBodyEntity;
import com.ghosts.abyss.quest.QuestDimension;
import com.ghosts.abyss.grab.GrabManager;
import com.ghosts.abyss.technique.TechniqueCooldownManager;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.mcreator.jujutsucraft.procedures.KeyResetTechniqueOnKeyPressedProcedure;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetCameraPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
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

/** Possession session with a damageable AI vessel and synchronized hidden controller. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class VesselPossession {
    // Fixed five-minute possession and ten-minute recovery cooldown.
    public static final int TEST_DURATION_TICKS = 20 * 60 * 5;
    public static final int POSSESSION_COOLDOWN_TICKS = 20 * 60 * 10;
    private static final String COOLDOWN_END = "abyss_possession_cooldown_end";
    private static final int CHARGE_TICKS = AbyssDomainCast.LONG_PRESS_MAX;
    private static final String RECOVERY = "abyss_possession_recovery";
    private static final Map<UUID, Session> ACTIVE = new HashMap<>();

    private static final class Session {
        VesselBodyEntity body;
        final UUID bodyId;
        int transferWait;
        int cameraRetry;
        boolean cameraTransfer;
        final GameType oldMode;
        final float originalMaxHealth;
        final double originalMaxEnergy;
        final double possessionMaxEnergy;
        boolean energyBoosted;
        int elapsed;
        float lastHealth;
        Vec3 lastPos;
        float yaw, pitch;
        Session(VesselBodyEntity body, GameType oldMode,
                float originalMaxHealth, double originalMaxEnergy, int fingers) {
            this.body = body;
            this.bodyId = body.getUUID();
            this.oldMode = oldMode;
            this.originalMaxHealth = originalMaxHealth;
            this.originalMaxEnergy = Math.max(0.0D, originalMaxEnergy);
            this.possessionMaxEnergy = Math.max(this.originalMaxEnergy, nativeEnergyFloor(fingers));
            snapshot();
        }
        void snapshot() {
            lastHealth = body.getHealth()
                    / body.getMaxHealth()
                    * originalMaxHealth;
            lastPos = body.position();
            yaw = body.getYRot();
            pitch = body.getXRot();
        }
    }

    private VesselPossession() {}

    /** WhenRespawnProcedure's native Sukuna CE capacity floor. */
    private static double nativeEnergyFloor(int fingers) {
        int f = Math.max(1, Math.min(20, fingers));
        return f <= 9 ? 3000.0D + (f - 1) * 300.0D
                : 8000.0D + (f - 10) * 1000.0D;
    }

    private static double clampEnergy(double value, double max) {
        return Math.max(0.0D, Math.min(value, max));
    }

    private static double normalEnergy(Session session, double current) {
        double reserve = session.energyBoosted
                ? session.possessionMaxEnergy - session.originalMaxEnergy : 0.0D;
        // Remove the temporary reserve, not the cost of techniques. Spending CE
        // during possession still reduces the ordinary pool, down to zero.
        return clampEnergy(current - reserve, session.originalMaxEnergy);
    }

    private static void beginEnergy(ServerPlayer player, Session session) {
        player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).ifPresent(vars -> {
            double reserve = session.possessionMaxEnergy - session.originalMaxEnergy;
            double current = clampEnergy(vars.PlayerCursePower, session.originalMaxEnergy);
            vars.PlayerCursePowerMAX = session.possessionMaxEnergy;
            vars.PlayerCursePower = clampEnergy(current + reserve, session.possessionMaxEnergy);
            session.energyBoosted = true;
            vars.syncPlayerVariables(player);
        });
    }

    private static void maintainEnergy(ServerPlayer player, Session session) {
        if (!session.energyBoosted) return;
        player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).ifPresent(vars -> {
            // JC can recalculate the ordinary cap on an advancement. Reassert
            // the temporary cap, but never grant the reserve a second time.
            double current = clampEnergy(vars.PlayerCursePower, session.possessionMaxEnergy);
            if (vars.PlayerCursePowerMAX != session.possessionMaxEnergy
                    || vars.PlayerCursePower != current) {
                vars.PlayerCursePowerMAX = session.possessionMaxEnergy;
                vars.PlayerCursePower = current;
                vars.syncPlayerVariables(player);
            }
        });
    }

    private static void restoreEnergy(ServerPlayer player, Session session) {
        if (!session.energyBoosted) return;
        player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).ifPresent(vars -> {
            vars.PlayerCursePower = normalEnergy(session, vars.PlayerCursePower);
            vars.PlayerCursePowerMAX = session.originalMaxEnergy;
            session.energyBoosted = false;
            vars.syncPlayerVariables(player);
        });
    }

    private static CompoundTag saved(ServerPlayer player) {
        CompoundTag root = player.getPersistentData();
        if (!root.contains(Player.PERSISTED_NBT_TAG, 10)) {
            root.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        }
        return root.getCompound(Player.PERSISTED_NBT_TAG);
    }

    public static long getRemainingCooldown(ServerPlayer player) {
        long persisted = Math.max(0L, saved(player).getLong(COOLDOWN_END)
                - player.server.overworld().getGameTime());
        return Math.max(persisted, TechniqueCooldownManager.getRemainingTicks(player, 2119));
    }

    private static void startPossessionCooldown(ServerPlayer player) {
        saved(player).putLong(COOLDOWN_END,
                player.server.overworld().getGameTime() + POSSESSION_COOLDOWN_TICKS);
        TechniqueCooldownManager.startCooldown(player, 2119, POSSESSION_COOLDOWN_TICKS);
    }

    private static void restorePossessionCooldown(ServerPlayer player) {
        long ticks = Math.max(0L, saved(player).getLong(COOLDOWN_END)
                - player.server.overworld().getGameTime());
        if (ticks > 0L) TechniqueCooldownManager.startCooldown(player, 2119,
                (int)Math.min(Integer.MAX_VALUE, ticks));
    }

    public static boolean isActive(ServerPlayer player) { return ACTIVE.containsKey(player.getUUID()); }

    public static boolean ownsBody(ServerPlayer player, VesselBodyEntity body) {
        Session session = ACTIVE.get(player.getUUID());
        return session != null && session.body == body;
    }

    public static int remainingTicks(VesselBodyEntity body) {
        if (!(body.level() instanceof ServerLevel level)) return 0;
        ServerPlayer player = body.vesselOwner().map(level.getServer().getPlayerList()::getPlayer).orElse(null);
        if (player == null) return 0;
        Session session = ACTIVE.get(player.getUUID());
        return session == null || session.body != body ? 0 : Math.max(0, TEST_DURATION_TICKS - session.elapsed);
    }

    public static boolean rejectCamera(ServerPlayer player, Entity requested) {
        Session session = ACTIVE.get(player.getUUID());
        if (session == null || requested == session.body) return false;
        // Vanilla resets the camera to self during dimension changes.
        if (requested == player && (session.cameraTransfer || session.body.isRemoved()
                || session.body.level() != player.level())) return false;
        return true;
    }

    /** Resolve the replacement with the same UUID after a vanilla dimension move. */
    private static VesselBodyEntity resolveBody(ServerPlayer player, Session session) {
        VesselBodyEntity old = session.body;
        if (!old.isRemoved()) return old;
        for (ServerLevel level : player.server.getAllLevels()) {
            Entity entity = level.getEntity(session.bodyId);
            if (!(entity instanceof VesselBodyEntity moved) || moved.isRemoved()
                    || !moved.vesselOwner().filter(player.getUUID()::equals).isPresent()) continue;
            session.body = moved;
            session.transferWait = 0;
            session.cameraRetry = 20;
            // An already-open shrine is not a closed-arena challenger. Until
            // overworld-initiated mixed clashes are implemented, close it on transfer.
            if (moved.getPersistentData().getBoolean("abyss_open_domain_session")) {
                if (OpenDomainLifecycle.isActive(moved.getUUID())) OpenDomainLifecycle.end(moved);
                else {
                    moved.getPersistentData().putBoolean("abyss_open_domain_session", false);
                    DomainLifecycle.clearCastState(moved);
                    DomainCooldown.apply(moved);
                }
            }
            session.snapshot();
            return moved;
        }
        return null;
    }

    /** Keep the hidden controller in the body's dimension before attaching its camera. */
    private static void followBody(ServerPlayer player, Session session, VesselBodyEntity body) {
        if (!(body.level() instanceof ServerLevel dest)) return;
        if (player.level() != dest) {
            session.cameraTransfer = true;
            try {
                player.setCamera(player);
                player.teleportTo(dest, body.getX(), body.getY(), body.getZ(), body.getYRot(), body.getXRot());
            } finally {
                session.cameraTransfer = false;
            }
            session.cameraRetry = 20;
        }
        if (player.level() == dest) {
            if (player.getCamera() != body) player.setCamera(body);
            // The real player retains a normal game mode. Move its ordinary chunk
            // tracking center with the vessel, not with the activation position.
            if (player.distanceToSqr(body) > 0.000001D) {
                player.moveTo(body.getX(), body.getY(), body.getZ(), body.getYRot(), body.getXRot());
            }
            player.setDeltaMovement(Vec3.ZERO);
            dest.getChunkSource().move(player);
        }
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
        long remaining = getRemainingCooldown(player);
        if (remaining > 0L) {
            VesselAwakening.clearCast(player);
            player.displayClientMessage(Component.literal(((remaining + 19) / 20) + "s"), true);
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
        var vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (vars == null) return;
        ServerLevel level = player.serverLevel();
        VesselBodyEntity body = VesselPossessionRegistry.BODY.get().create(level);
        if (body == null) return;
        body.setVesselOwner(player.getUUID());
        body.moveTo(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
        body.setYHeadRot(player.getYRot());
        body.setYBodyRot(player.getYRot());
        float healthRatio = player.getHealth() / player.getMaxHealth();

        body.setHealth(body.getMaxHealth() * healthRatio);
        // The original retains its items. Copying inventory/equipment to the body is deliberately avoided.
        // The controller becomes non-interactive once possession starts.
        // Check block collisions, not entity collisions with that player.
        if (level.getBlockCollisions(body, body.getBoundingBox()).iterator().hasNext()
                || !level.getWorldBorder().isWithinBounds(body.getBoundingBox())
                || !level.addFreshEntity(body)) {
            body.discard();
            player.displayClientMessage(Component.literal("There is not enough space for possession."), true);
            return;
        }
        Session session = new Session(
                body,
                player.gameMode.getGameModeForPlayer(),
                player.getMaxHealth(),
                vars.PlayerCursePowerMAX,
                VesselAwakening.fingerCount(player)
        );
        writeRecovery(player, session);
        // Close the inventory before beginning the custom possession state.
        player.closeContainer();
        player.stopUsingItem();
        ACTIVE.put(player.getUUID(), session);
        VesselGhostState.set(player, true);
        beginEnergy(player, session);
        writeRecovery(player, session);
        // The server tick attaches the camera after the new entity has begun tracking.
        player.displayClientMessage(Component.literal(((TEST_DURATION_TICKS + 19) / 20) + "s"), true);
    }

    private static void writeRecovery(ServerPlayer player, Session session) {
        CompoundTag data = new CompoundTag();
        data.putString("mode", session.oldMode.getName());
        data.putFloat("health", session.lastHealth);
        data.putDouble("original_max_ce", session.originalMaxEnergy);
        player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).ifPresent(vars ->
                data.putDouble("return_ce", normalEnergy(session, vars.PlayerCursePower)));
        saved(player).put(RECOVERY, data);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        Session session = ACTIVE.get(player.getUUID());
        if (session == null) return;
        if (!player.isAlive() || player.gameMode.getGameModeForPlayer() != session.oldMode) {
            finish(player, session, false);
            return;
        }
        VesselBodyEntity body = resolveBody(player, session);
        if (body == null) {
            // A changed-dimension entity is briefly absent from its old level.
            // Allow a short bounded retry, never recreate a dead/discarded vessel.
            if (session.body.getRemovalReason() == Entity.RemovalReason.CHANGED_DIMENSION
                    && ++session.transferWait <= 20 && ++session.elapsed < TEST_DURATION_TICKS) return;
            finish(player, session, session.lastHealth <= 0.0F);
            return;
        }
        session.snapshot();
        if (!body.isAlive()) {
            finish(player, session, true);
            return;
        }
        if (player.level() != body.level()) followBody(player, session, body);
        if (!VesselAwakening.isVessel(player)) {
            finish(player, session, false);
            return;
        }
        if (++session.elapsed >= TEST_DURATION_TICKS) {
            finish(player, session, false);
            return;
        }
        maintainEnergy(player, session);
        player.setDeltaMovement(Vec3.ZERO);
        player.fallDistance = 0;
        if (player.getPersistentData().getDouble("skill") != 0 || player.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get())) {
            VesselAwakening.clearCast(player);
        }
        // Existing arena clash logic may evacuate the vessel on a win.
        VesselDomainClash.tick(player, body);
        body = resolveBody(player, session);
        if (body == null) return;
        if (session.elapsed >= 2) followBody(player, session, body);
        if (player.level() == body.level()
                && (session.elapsed == 5 || session.elapsed == 10 || session.elapsed == 20
                    || session.cameraRetry == 18 || session.cameraRetry == 15
                    || session.cameraRetry == 10 || session.cameraRetry == 1)) {
            player.connection.send(new ClientboundSetCameraPacket(body));
        }
        if (session.cameraRetry > 0) session.cameraRetry--;
        session.snapshot();
        writeRecovery(player, session);
        if (session.elapsed % 20 == 0) {
            player.displayClientMessage(Component.literal(
                    ((TEST_DURATION_TICKS - session.elapsed + 19) / 20) + "s"), true);
        }
    }

    private static void finish(ServerPlayer player, Session session, boolean bodyDied) {
        // Unlock the camera BEFORE calling vanilla mode/camera restoration.
        if (!ACTIVE.remove(player.getUUID(), session)) return;
        VesselBodyEntity resolved = resolveBody(player, session);
        VesselBodyEntity body = resolved == null ? session.body : resolved;
        if (!body.isRemoved()) session.snapshot();
        bodyDied |= session.lastHealth <= 0.0F;
        try {
            // End the open shrine before restoring the player or discarding the body.
            VesselShrineAI.discardHeldFlame(body);
            OpenDomainLifecycle.end(body);
            VesselDomainClash.cancel(player, body);
            // Ending a winning caster's arena may create a new body instance.
            resolved = resolveBody(player, session);
            if (resolved != null) {
                body = resolved;
                session.snapshot();
            }
            restoreEnergy(player, session);
            // Update the recovery record before attempting the rest of the handoff.
            writeRecovery(player, session);
            player.setCamera(player);
            VesselGhostState.set(player, false);
            player.setGameMode(session.oldMode);
            startPossessionCooldown(player);
            if (player.isAlive() && !body.isRemoved() && body.level() instanceof ServerLevel dest
                    && player.level() != dest) {
                player.teleportTo(dest, session.lastPos.x, session.lastPos.y, session.lastPos.z, session.yaw, session.pitch);
            } else if (player.isAlive() && player.level() == body.level()) {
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
            VesselGhostState.set(player, false);
            VesselBodyEntity remaining = resolveBody(player, session);
            VesselBodyEntity cleanup = remaining == null ? body : remaining;
            try { VesselShrineAI.discardHeldFlame(cleanup); }
            finally { cleanup.discard(); }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || isActive(player)) return;
        VesselGhostState.set(player, false);
        restorePossessionCooldown(player);
        if (!saved(player).contains(RECOVERY, 10)) return;
        CompoundTag recovery = saved(player).getCompound(RECOVERY);
        GameType oldMode = switch (recovery.getString("mode")) {
            case "creative" -> GameType.CREATIVE;
            case "adventure" -> GameType.ADVENTURE;
            default -> GameType.SURVIVAL;
        };
        player.setCamera(player);
        player.setGameMode(oldMode);
        startPossessionCooldown(player);
        // Backwards compatible with recovery records created before CE scaling.
        if (recovery.contains("original_max_ce") && recovery.contains("return_ce")) {
            player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).ifPresent(vars -> {
                vars.PlayerCursePowerMAX = Math.max(0.0D, recovery.getDouble("original_max_ce"));
                vars.PlayerCursePower = clampEnergy(recovery.getDouble("return_ce"), vars.PlayerCursePowerMAX);
                vars.syncPlayerVariables(player);
            });
        }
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
