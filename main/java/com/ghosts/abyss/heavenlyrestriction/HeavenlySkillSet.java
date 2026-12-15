package com.ghosts.abyss.heavenlyrestriction;

import com.ghosts.abyss.ability.ScannedAbility;
import com.ghosts.abyss.network.ModNetwork;
import com.ghosts.abyss.network.PacketSyncAbilities;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.mcreator.jujutsucraft.procedures.TechniqueDecideProcedure;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.network.PacketDistributor;
import java.util.List;

/** Explicit two-skill wheel, following IshigoriSkills and Mahito's wheel. */
public final class HeavenlySkillSet {
    public static final int TECHNIQUE = -1;
    public static final int ATTACK = 0, FLASH = 10;
    // Used only for the shared individual cooldown HUD, never for JC execution.
    public static final int FLASH_ID = TECHNIQUE * 100 + FLASH;
    public static final String FLASH_NAME = "Flash Step";
    private HeavenlySkillSet() {}

    public static boolean active(Player p) {
        return HeavenlyRestriction.full(p) && HeavenlyRestriction.activeTechnique(p) == TECHNIQUE;
    }
    public static String attackName() { return Component.translatable("jujutsu.technique.attack1").getString(); }
    public static boolean validSlot(double slot) { return slot == ATTACK || slot == FLASH; }
    public static boolean canonical(double slot, String name) {
        return slot == ATTACK ? attackName().equals(name) : slot == FLASH && FLASH_NAME.equals(name);
    }
    public static boolean canonical(JujutsucraftModVariables.PlayerVariables v) {
        return canonical(v.PlayerSelectCurseTechnique, v.PlayerSelectCurseTechniqueName)
                && v.PhysicalAttack && !v.PassiveTechnique && v.PlayerSelectCurseTechniqueCost == 0D
                && v.PlayerSelectCurseTechniqueCostOrgin == 0D;
    }
    public static void describe(ServerPlayer p, int slot) {
        if (!active(p) || !validSlot(slot)) return;
        TechniqueDecideProcedure.execute(p, false, true, 0D, TECHNIQUE, slot,
                slot == FLASH ? FLASH_NAME : attackName());
    }
    public static void select(ServerPlayer p) {
        var v = p.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (v == null || !active(p)) return;
        double slot = v.PlayerSelectCurseTechnique;
        if (!validSlot(slot)) describe(p, ATTACK);
        else if (v.noChangeTechnique) describe(p, (int)slot);
        else describe(p, slot == ATTACK ? FLASH : ATTACK);
    }
    public static void syncCatalog(ServerPlayer p) {
        ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new PacketSyncAbilities(List.of(
                new ScannedAbility(TECHNIQUE, ATTACK, attackName(), 0D, true, false, true),
                new ScannedAbility(TECHNIQUE, FLASH, FLASH_NAME, 0D, true, false, true))));
    }
}
