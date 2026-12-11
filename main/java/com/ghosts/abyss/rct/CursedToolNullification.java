package com.ghosts.abyss.rct;

import com.ghosts.abyss.angel.TechniqueExtinguishment;
import com.ghosts.abyss.gojo.ControlledBlueManager;
import com.ghosts.abyss.gojo.ControlledRedManager;
import net.mcreator.jujutsucraft.entity.BlueEntity;
import net.mcreator.jujutsucraft.entity.RedEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import java.util.UUID;

/** Existing JC spear/rope contact hooks; shared cancellation with Jacob's Ladder. */
public final class CursedToolNullification {
    private CursedToolNullification() {}

    public static void onContact(Entity entity) {
        if (!(entity instanceof LivingEntity victim) || !(victim.level() instanceof ServerLevel level)
                || !victim.isAlive() || victim.isRemoved()) return;
        if (tryRemoveOrb(victim)) return;
        RctSuppression.apply(victim);
        var data = victim.getPersistentData();
        String key = "abyss_cursed_tool_recall_tick";
        long now = level.getGameTime();
        if (!data.contains(key) || data.getLong(key) != now) {
            data.putLong(key, now);
            TechniqueExtinguishment.cleanup(victim, true);
        }
    }

    /** Immediate removal rather than damage; never detonate a controlled Red. */
    public static boolean tryRemoveOrb(LivingEntity orb) {
        if (!(orb.level() instanceof ServerLevel level) || orb.isRemoved()) return false;
        if (!((orb instanceof BlueEntity blue && !blue.getEntityData().get(BlueEntity.DATA_flag_purple))
                || (orb instanceof RedEntity red && !red.getEntityData().get(RedEntity.DATA_flag_purple)))) return false;
        String ownerId = orb.getPersistentData().getString("OWNER_UUID");
        ServerPlayer owner = null;
        try { owner = level.getServer().getPlayerList().getPlayer(UUID.fromString(ownerId)); }
        catch (IllegalArgumentException ignored) {}
        if (owner != null && owner.level() == level) {
            var data = owner.getPersistentData();
            String key = orb instanceof BlueEntity ? "abyss_blue_entity_id" : "abyss_red_entity_id";
            if (data.hasUUID(key) && data.getUUID(key).equals(orb.getUUID())) {
                if (orb instanceof BlueEntity) ControlledBlueManager.cleanup(owner);
                else ControlledRedManager.cleanup(owner);
            }
        }
        if (!orb.isRemoved()) orb.discard();
        return true;
    }
}
