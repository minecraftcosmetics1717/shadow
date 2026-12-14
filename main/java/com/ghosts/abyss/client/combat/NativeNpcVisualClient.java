package com.ghosts.abyss.client.combat;

import com.ghosts.abyss.combat.CombatNetwork;
import com.ghosts.abyss.combat.npc.NativeNpcVisualNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Mob;

public final class NativeNpcVisualClient {
    private NativeNpcVisualClient() {}
    public static void receive(NativeNpcVisualNetwork.Swing s) {
        var level = Minecraft.getInstance().level;
        if (level == null || !(level.getEntity(s.entityId()) instanceof Mob mob) || !mob.getUUID().equals(s.uuid())) return;
        CombatSwingEffects.spawnNative(mob, new CombatNetwork.Visual(s.entityId(), s.uuid(), CombatNetwork.SOUND,
                s.type(), s.index(), 1, 0F, s.offHand(), 1F), s.center(), s.yaw(), s.pitch());
        // JC already plays the native swing sound. Do not layer Better Combat's sound on top.
    }
}
