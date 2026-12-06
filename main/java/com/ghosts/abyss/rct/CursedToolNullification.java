package com.ghosts.abyss.rct;

import com.ghosts.abyss.gojo.ControlledBlueManager;
import com.ghosts.abyss.gojo.ControlledRedManager;
import com.ghosts.abyss.tenshadows.CursedToolRecall;
import net.mcreator.jujutsucraft.entity.BlueEntity;
import net.mcreator.jujutsucraft.entity.RedEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import java.util.UUID;

/** Invoked only from JC's actual spear/rope technique-cancellation branches. */
public final class CursedToolNullification {
    private CursedToolNullification() {}

    public static void onContact(Entity entity) {
        if (!(entity instanceof LivingEntity victim) || !(victim.level() instanceof ServerLevel level)
                || !victim.isAlive() || victim.isRemoved()) return;
        // Do not turn Red into its FIRED impact state. Discard directly.
        if ((victim instanceof BlueEntity blue && !blue.getEntityData().get(BlueEntity.DATA_flag_purple))
                || (victim instanceof RedEntity red && !red.getEntityData().get(RedEntity.DATA_flag_purple))) {
            removeOrb(level, victim);
            return;
        }
        RctSuppression.apply(victim);
        if (victim instanceof ServerPlayer player) {
            // The same native attack can reach both tool procedures in one tick.
            long now = level.getGameTime();
            var data = player.getPersistentData();
            String key = "abyss_cursed_tool_recall_tick";
            if (!data.contains(key) || data.getLong(key) != now) {
                data.putLong(key, now);
                CursedToolRecall.recall(player);
            }
        }
    }

    private static void removeOrb(ServerLevel level, LivingEntity orb) {
        String ownerId = orb.getPersistentData().getString("OWNER_UUID");
        ServerPlayer owner = null;
        try {
            owner = level.getServer().getPlayerList().getPlayer(UUID.fromString(ownerId));
        } catch (IllegalArgumentException ignored) {}
        // Only clear the control session that belongs to THIS orb.
        // An older flying Red must not cancel a newer controlled Red.
        if (owner != null && owner.level() == level) {
            var data = owner.getPersistentData();
            String key = orb instanceof BlueEntity ? "abyss_blue_entity_id" : "abyss_red_entity_id";
            if (data.hasUUID(key) && data.getUUID(key).equals(orb.getUUID())) {
                if (orb instanceof BlueEntity) ControlledBlueManager.cleanup(owner);
                else ControlledRedManager.cleanup(owner);
            }
        }
        if (!orb.isRemoved()) orb.discard();
    }
}
