package com.ghosts.abyss.yuta;

import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.mcreator.jujutsucraft.procedures.TechniqueDecideProcedure;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** Stable append-only library; enabled is independent from permanent acquisition. */
public final class YutaTechniqueRegistry {
    public static final String KEY_LIST = "jslop_yuta_registered";
    public static final String KEY_DOMAIN = "jslop_yuta_domain_idx";
    public static final String KEY_ENABLED = "enabled";
    // Safety ceiling for packet size, not the old 40-entry gameplay cap.
    public static final int MAX_COUNT = 512;
    private YutaTechniqueRegistry() {}

    public static ListTag getList(ServerPlayer p) { return p.getPersistentData().getList(KEY_LIST, Tag.TAG_COMPOUND); }
    public static int getCount(ServerPlayer p) { return getList(p).size(); }
    public static boolean canRegister(ServerPlayer p) { return getCount(p) < MAX_COUNT; }
    public static boolean enabled(CompoundTag entry) { return !entry.contains(KEY_ENABLED, Tag.TAG_BYTE) || entry.getBoolean(KEY_ENABLED); }
    public static boolean isEnabled(ServerPlayer p, int index) {
        ListTag list = getList(p);
        return index >= 0 && index < list.size() && enabled(list.getCompound(index));
    }
    public static boolean isSkillEnabled(ServerPlayer p, int skill) {
        ListTag list = getList(p);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag e = list.getCompound(i);
            if (e.getDouble("skill") == skill && enabled(e)) return true;
        }
        return false;
    }
    public static boolean locked(ServerPlayer p) {
        var d = p.getPersistentData();
        // Include charge and clashes, not just a successful sure-hit.
        return d.getDouble("skill") == 520D || (d.getDouble("skill_domain") == 5D
                && p.hasEffect(JujutsucraftModMobEffects.DOMAIN_EXPANSION.get()));
    }
    public static int getDomainIdx(ServerPlayer p) {
        var d = p.getPersistentData();
        int index = d.contains(KEY_DOMAIN, Tag.TAG_INT) ? d.getInt(KEY_DOMAIN) : -1;
        return isEnabled(p, index) ? index : -1;
    }
    public static void setDomainIdx(ServerPlayer p, int index) {
        if (locked(p)) return;
        if (index == -1 || isEnabled(p, index)) p.getPersistentData().putInt(KEY_DOMAIN, index);
    }
    public static boolean setEnabled(ServerPlayer p, int index, boolean value) {
        if (!hasYutaCT(p) || locked(p)) return false;
        ListTag list = getList(p);
        if (index < 0 || index >= list.size()) return false;
        list.getCompound(index).putBoolean(KEY_ENABLED, value);
        p.getPersistentData().put(KEY_LIST, list);
        if (!value) {
            var d = p.getPersistentData();
            if (d.contains(KEY_DOMAIN, Tag.TAG_INT) && d.getInt(KEY_DOMAIN) == index) d.putInt(KEY_DOMAIN, -1);
            // Do not leave the player looking at an ability they just disabled.
            var v = p.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
            if (v != null && (v.SecondTechnique ? v.PlayerCurseTechnique2 : v.PlayerCurseTechnique) == 5D
                    && v.PlayerSelectCurseTechnique == 100D + index) {
                TechniqueDecideProcedure.execute(p, false, true, 0D, 5D, 2D,
                        Component.translatable("jujutsu.technique.attack3").getString());
            }
        }
        return true;
    }
    public static void register(ServerPlayer p, double skill, double cooldownTicks, String name, String shikigamiName, double shikigamiHp, double ceCost) {
        ListTag list = getList(p);
        if (locked(p) || list.size() >= MAX_COUNT) return;
        CompoundTag e = new CompoundTag();
        e.putDouble("skill", skill); e.putDouble("cooldown_ticks", cooldownTicks);
        e.putString("name", name); e.putString("shikigami_name", shikigamiName);
        e.putDouble("shikigami_hp", shikigamiHp); e.putDouble("ce_cost", ceCost);
        e.putBoolean(KEY_ENABLED, true);
        list.add(e); p.getPersistentData().put(KEY_LIST, list);
    }
    /** Retain binary/source compatibility, but permanent deletion is retired. */
    @Deprecated public static void remove(ServerPlayer p, int index) {}
    public static boolean hasYutaCT(ServerPlayer p) {
        var v = p.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        return v != null && (v.PlayerCurseTechnique == 5D || v.PlayerCurseTechnique2 == 5D);
    }
}
