package com.ghosts.abyss.quest;

import com.ghosts.abyss.domain.core.DomainDimension;
import com.ghosts.abyss.domain.core.DomainInstanceManager;
import com.ghosts.abyss.domain.open.OpenDomainLifecycle;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/** Server-side entry/exit. Reusable by future quest entrance blocks. */
public final class QuestTravel {
    private static final String RETURN_KEY = "abyss_quest_return";

    private QuestTravel() {}

    private static boolean fail(ServerPlayer player, String message) {
        player.sendSystemMessage(Component.literal(message));
        return false;
    }

    public static boolean enterTest(ServerPlayer player) {
        ServerLevel destination = player.server.getLevel(QuestDimension.ID);
        if (destination == null) return fail(player, "Quest dimension is not loaded.");
        if (QuestDimension.isQuestWorld(player.level())) {
            return fail(player, "You are already in the quest dimension.");
        }
        return enterSewer(player);
    }

    /** Entry point for future overworld sewer grate interactions. */
    public static boolean enterSewer(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator()) return false;
        if (QuestDimension.isQuestWorld(player.level())) {
            return fail(player, "You are already in the quest dimension.");
        }
        if (player.level().dimension().equals(DomainDimension.ID)
                || DomainInstanceManager.getByOwner(player.getUUID()) != null
                || OpenDomainLifecycle.isActive(player.getUUID())
                || player.hasEffect(JujutsucraftModMobEffects.DOMAIN_EXPANSION.get())) {
            return fail(player, "Leave your domain before entering a quest location.");
        }
        ServerLevel destination = player.server.getLevel(QuestDimension.ID);
        if (destination == null) return fail(player, "Quest dimension is not loaded.");
        if (!SewerLocation.ensureBuilt(destination, player)) return false;
        BlockPos arrival = SewerLocation.ARRIVAL;
        return enterLocation(player, arrival.getX() + 0.5, arrival.getY(),
                arrival.getZ() + 0.5, SewerLocation.ARRIVAL_YAW, 0.0F, SewerLocation.ID);
    }

    public static boolean isSewerVisit(ServerPlayer player) {
        CompoundTag saved = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        return SewerLocation.ID.equals(saved.getCompound(RETURN_KEY).getString("location"));
    }

    /** Enter a specific quest location; save the original location only on entry. */
    public static boolean enter(ServerPlayer player, double x, double y, double z,
                                float yaw, float pitch) {
        return enterLocation(player, x, y, z, yaw, pitch, "");
    }

    private static boolean enterLocation(ServerPlayer player, double x, double y, double z,
                                         float yaw, float pitch, String location) {
        if (!player.isAlive() || player.isSpectator()) return false;
        if (QuestDimension.isQuestWorld(player.level())) {
            return fail(player, "You are already in the quest dimension.");
        }
        if (player.level().dimension().equals(DomainDimension.ID)
                || DomainInstanceManager.getByOwner(player.getUUID()) != null
                || OpenDomainLifecycle.isActive(player.getUUID())
                || player.hasEffect(JujutsucraftModMobEffects.DOMAIN_EXPANSION.get())) {
            return fail(player, "Leave your domain before entering a quest location.");
        }
        ServerLevel destination = player.server.getLevel(QuestDimension.ID);
        if (destination == null) return fail(player, "Quest dimension is not loaded.");
        destination.getChunkAt(BlockPos.containing(x, y, z));
        if (!destination.noCollision(player, player.getBoundingBox().move(
                x - player.getX(), y - player.getY(), z - player.getZ()))) {
            return fail(player, "The quest arrival location is obstructed.");
        }

        CompoundTag saved = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        CompoundTag previous = saved.getCompound(RETURN_KEY);
        CompoundTag origin = new CompoundTag();
        origin.putString("location", location);
        origin.putString("dimension", player.level().dimension().location().toString());
        origin.putDouble("x", player.getX());
        origin.putDouble("y", player.getY());
        origin.putDouble("z", player.getZ());
        origin.putFloat("yaw", player.getYRot());
        origin.putFloat("pitch", player.getXRot());
        saved.put(RETURN_KEY, origin);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, saved);

        player.stopRiding();
        player.teleportTo(destination, x, y, z, yaw, pitch);
        if (!QuestDimension.isQuestWorld(player.level())) {
            if (previous.isEmpty()) saved.remove(RETURN_KEY);
            else saved.put(RETURN_KEY, previous);
            player.getPersistentData().put(Player.PERSISTED_NBT_TAG, saved);
            return fail(player, "Quest travel was blocked.");
        }
        player.setDeltaMovement(0, 0, 0);
        player.fallDistance = 0;
        return true;
    }

    public static boolean exit(ServerPlayer player) {
        if (!QuestDimension.isQuestWorld(player.level())) {
            return fail(player, "You are not in the quest dimension.");
        }
        CompoundTag saved = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (!saved.contains(RETURN_KEY, Tag.TAG_COMPOUND)) {
            return fail(player, "No saved return location. Ask an operator to teleport you out.");
        }
        CompoundTag origin = saved.getCompound(RETURN_KEY);
        ResourceLocation id = ResourceLocation.tryParse(origin.getString("dimension"));
        ServerLevel destination = id == null ? null : player.server.getLevel(
                ResourceKey.create(Registries.DIMENSION, id));
        if (destination == null || QuestDimension.isQuestWorld(destination)) {
            return fail(player, "The saved return dimension is unavailable.");
        }
        double x = origin.getDouble("x"), y = origin.getDouble("y"), z = origin.getDouble("z");
        destination.getChunkAt(BlockPos.containing(x, y, z));
        if (!destination.noCollision(player, player.getBoundingBox().move(
                x - player.getX(), y - player.getY(), z - player.getZ()))) {
            return fail(player, "Your original entrance is obstructed. Ask an operator for help.");
        }
        player.stopRiding();
        player.teleportTo(destination, x, y, z, origin.getFloat("yaw"), origin.getFloat("pitch"));
        if (player.level() != destination) return fail(player, "Return travel was blocked.");
        player.setDeltaMovement(0, 0, 0);
        player.fallDistance = 0;
        clearReturn(player);
        return true;
    }

    public static void clearReturn(ServerPlayer player) {
        CompoundTag saved = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        saved.remove(RETURN_KEY);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, saved);
    }
}
