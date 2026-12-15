package com.ghosts.abyss.heavenlyrestriction;

import com.ghosts.abyss.ability.AbilityScanHandler;
import com.ghosts.abyss.combat.CombatProfiles;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.mcreator.jujutsucraft.procedures.TechniqueDecideProcedure;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/** Correct stale wheel entries and refresh the catalog on entering/leaving full HR. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class HeavenlySkillSync {
    private static final Set<ServerPlayer> ACTIVE = Collections.newSetFromMap(new WeakHashMap<>());
    private HeavenlySkillSync() {}
    @SubscribeEvent public static void tick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayer p) || !p.isAlive()) return;
        var v = p.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (v == null) return;
        boolean idle = !CombatProfiles.nativeItemCast(p) && p.getPersistentData().getDouble("skill") == 0D
                && !p.hasEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get())
                && !p.getPersistentData().getBoolean("PRESS_Z");
        if (HeavenlySkillSet.active(p)) {
            if (ACTIVE.add(p)) HeavenlySkillSet.syncCatalog(p);
            if (idle && !HeavenlySkillSet.canonical(v)) HeavenlySkillSet.describe(p, HeavenlySkillSet.ATTACK);
        } else if (ACTIVE.contains(p) || HeavenlySkillSet.FLASH_NAME.equals(v.PlayerSelectCurseTechniqueName)) {
            if (!idle) return;
            ACTIVE.remove(p);
            if (HeavenlySkillSet.FLASH_NAME.equals(v.PlayerSelectCurseTechniqueName)) {
                TechniqueDecideProcedure.execute(p, false, true, 0D, HeavenlyRestriction.activeTechnique(p),
                        HeavenlySkillSet.ATTACK, HeavenlySkillSet.attackName());
            }
            AbilityScanHandler.scanAndSync(p);
        }
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) ACTIVE.remove(p);
    }
}
