package com.ghosts.abyss.technique;

import com.ghosts.abyss.heavenlyrestriction.HeavenlySkillSet;
import com.ghosts.abyss.vessel.YujiShrineMoves;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.mcreator.jujutsucraft.entity.RikaEntity;
import net.mcreator.jujutsucraft.entity.Rika2Entity;

public final class TechniqueCooldownManager {
    private static final String COOLDOWNS_KEY = "abyss_individual_cooldowns";
    private static final String POST_DOMAIN_COOLDOWN_KEY = "abyss_post_domain_cooldown_end";
    public static final int POST_DOMAIN_COOLDOWN_TICKS = 20 * 45;
    private TechniqueCooldownManager() {}

    private static final int[] MANAGED_SKILLS = {
            // Sukuna
            105, 106, 107, 108, 111, 112, 113,
            // Gojo
            206, 207, 208, 209, 215,
            // Choso / Blood Manipulation
            1005, 1006, 1007, 1008, 1010, 1011, 1016, 1018, 1019,
            // Hakari
            2904, 2905, 2906, 2907,
            // Naoya
            1907, 1910,
            // Uraume
            2405, 2406, 2408, 2409,
            // Dagon
            805, 806, 807, 809, 810,
            // Yuki Tsukumo
            904, 905, 906,
            // Yorozu
            3905, 3906, 3907, 3908, 3909,
            // Nanami
            1305, 1306, 1307, 1310,
            // Angel
            2815,
            // Ryu Ishigori
            1205, 1206, 1207, 1208,
            // Jogo
            405, 406, 407, 408, 409, 415,
            // Megumi / Ten Shadows
            603, 605, 606, 607, 608, 609, 610, 611, 612, 613, 614, 615, 617, 623,
            // Kashimo
            703, 704, 716, 717, 719,
            // Physical Gifted; Flash Step owns its timer directly.
            -100, -99, -98, -95, -94, -93, HeavenlySkillSet.FLASH_ID,
            // Nobara Kugisaki
            3405, 3406, 3407,
            // Junpei
            3505, 3506,
            // Aoi
            2003, 2004, 2005, 2006, 2007, 2008, 2015,
            // Uro Takako
            3809, 3810,
            // Mahito
            1503, 1504, 1505, 1506, 1507, 1508, 1509, 1510, 1511, 1515, 1516,
            // Cursed Speech
            304, 305, 306, 307, 308, 309,
            // Yuji Itadori / Sukuna Possession (physical attacks remain shared)
            2109, 2112, 2113, 2114, 2115, 2116, 2117, 2118, 2119,
            // Kaori Itadori
            4105, 4110,
            // Masamichi Yaga
            3306, 3310, 3315,
            // Ogi Zenin
            2605, 2611, 2612, 2613, 2614, 2615, 2619,
            // Hanami
            1405, 1406, 1410, 1415,
            // Reggie Star
            4405, 4410, 4411, 4415,
            // Kurourushi
            2304, 2305, 2306, 2307, 2308,
            // Miguel
            3005, 3006,
            // Higuruma
            2705, 2706, 2707, 2708, 2710, 2711, 2719,
            // Nishimiya
            3605, 3606, 3610,
            // Chojuro
            3205, 3209,
            // Kusakabe
            3105, 3107,
            // Smallpox Deity
            2505, 2506,
            // Ranta Zenin
            4610,
            // Dhruv
            3705, 3706,
            // Takaba
            1705, 1710, 1715,
            // Jinichi Zenin
            2205, 2207, 2208, 2210,
            // Yuta Okkotsu / Copy
            503, 504, 505, 506, 507, 510, 511, 515,
            // Hazenoki
            4505, 4510,
            // Geto / Cursed Spirit Manipulation
            1812, 1815
    };

    public static int[] getManagedSkillIds() { return MANAGED_SKILLS.clone(); }

    public static boolean isManaged(int skillId) {
        for (int id : MANAGED_SKILLS) if (id == skillId) return true;
        return false;
    }

    public static boolean usesCombatCooldown(int skillId) {
        return switch (skillId) {
            case 108, 111, 112, 113, 1208,
                    1503, 1504, 1511, 1516, 2904,
                    904, 3905, 3906, 3907,
                    1306, 1307, 703, 704, 719,
                    2003, 2004, 2006, 2007, 2015,
                    -100, -99, -98, -95, -94, -93, HeavenlySkillSet.FLASH_ID,
                    2304, 3006, 3809,
                    2705, 2706, 2707, 2708, 2710, 2711, 2719,
                    3105, 3107, 1706, 503, 504 -> true;
            default -> false;
        };
    }

    public static int getSelectedSkill(ServerPlayer player) {
        var vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (vars == null) return 0;
        double technique = vars.SecondTechnique ? vars.PlayerCurseTechnique2 : vars.PlayerCurseTechnique;
        double slot = vars.PlayerSelectCurseTechnique;
        return (int) Math.round(technique * 100.0D + slot);
    }
    private static final ThreadLocal<Entity> DESPAWNING_RIKA = new ThreadLocal<>();

    public static void beginRikaDespawn(Entity entity) {
        DESPAWNING_RIKA.remove();
        if (entity instanceof RikaEntity || entity instanceof Rika2Entity) DESPAWNING_RIKA.set(entity);
    }
    public static void endRikaDespawn() { DESPAWNING_RIKA.remove(); }

    public static boolean captureRikaDespawnCooldown(ServerPlayer player, int durationTicks) {
        Entity rika = DESPAWNING_RIKA.get();
        if (rika == null || durationTicks <= 0) return false;
        if (!player.getStringUUID().equals(rika.getPersistentData().getString("OWNER_UUID"))) return false;
        boolean partial = rika.getPersistentData().getBoolean("abyss_partial_rika");
        var data = player.getPersistentData();
        if (data.hasUUID("jslop_partial_rika_uuid")
                && data.getUUID("jslop_partial_rika_uuid").equals(rika.getUUID())) {
            partial = true;
            data.remove("jslop_partial_rika_uuid");
        }
        startCooldown(player, partial ? 511 : 510, durationTicks);
        DESPAWNING_RIKA.remove();
        return true;
    }

    private static long now(ServerPlayer player) {
        return player.serverLevel().getServer().overworld().getGameTime();
    }
    public static void startPostDomainCooldown(LivingEntity entity) {
        startPostDomainCooldown(entity, POST_DOMAIN_COOLDOWN_TICKS);
    }
    public static void startPostDomainCooldown(LivingEntity entity, int durationTicks) {
        if (!(entity instanceof ServerPlayer player)) return;
        CompoundTag data = player.getPersistentData();
        long endTick = now(player) + durationTicks;
        long previousEnd = data.getLong(POST_DOMAIN_COOLDOWN_KEY);
        if (endTick > previousEnd) data.putLong(POST_DOMAIN_COOLDOWN_KEY, endTick);
    }
    public static int getPostDomainRemainingTicks(ServerPlayer player) {
        long endTick = player.getPersistentData().getLong(POST_DOMAIN_COOLDOWN_KEY);
        long remaining = Math.max(0L, endTick - now(player));
        return (int) Math.min(remaining, Integer.MAX_VALUE);
    }
    public static boolean accelerateNonPhysicalCooldowns(ServerPlayer player, int extraTicks) {
        if (extraTicks <= 0) return false;
        CompoundTag data = player.getPersistentData();
        long currentTick = now(player);
        boolean changed = false;
        long burnoutEnd = data.getLong(POST_DOMAIN_COOLDOWN_KEY);
        if (burnoutEnd - currentTick > 0L) {
            data.putLong(POST_DOMAIN_COOLDOWN_KEY, Math.max(currentTick, burnoutEnd - extraTicks));
            changed = true;
        }
        CompoundTag cooldowns = data.getCompound(COOLDOWNS_KEY);
        boolean changedSkills = false;
        for (int skillId : MANAGED_SKILLS) {
            if (usesCombatCooldown(skillId) || skillId == 2119) continue;
            String key = Integer.toString(skillId);
            long end = cooldowns.getLong(key);
            if (end - currentTick > 0L) {
                cooldowns.putLong(key, Math.max(currentTick, end - extraTicks));
                changed = true;
                changedSkills = true;
            }
        }
        if (changedSkills) data.put(COOLDOWNS_KEY, cooldowns);
        return changed;
    }
    public static boolean acceleratePhysicalCooldowns(ServerPlayer player, int extraTicks) {
        if (extraTicks <= 0) return false;
        CompoundTag data = player.getPersistentData();
        long currentTick = now(player);
        CompoundTag cooldowns = data.getCompound(COOLDOWNS_KEY);
        boolean changed = false;
        for (int skillId : MANAGED_SKILLS) {
            if (!usesCombatCooldown(skillId)) continue;
            String key = Integer.toString(skillId);
            long end = cooldowns.getLong(key);
            if (end > currentTick) {
                cooldowns.putLong(key, Math.max(currentTick, end - extraTicks));
                changed = true;
            }
        }
        if (changed) data.put(COOLDOWNS_KEY, cooldowns);
        return changed;
    }
    public static boolean isSelectedPhysicalSkill(ServerPlayer player) {
        var vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        return vars != null && vars.PhysicalAttack;
    }
    public static void copyPostDomainCooldown(Player original, Player replacement) {
        long endTick = original.getPersistentData().getLong(POST_DOMAIN_COOLDOWN_KEY);
        if (endTick > 0L) replacement.getPersistentData().putLong(POST_DOMAIN_COOLDOWN_KEY, endTick);
    }
    public static void copyPossessionCooldown(Player original, Player replacement) {
        CompoundTag oldCooldowns = original.getPersistentData().getCompound(COOLDOWNS_KEY);
        CompoundTag newCooldowns = replacement.getPersistentData().getCompound(COOLDOWNS_KEY);
        long endTick = oldCooldowns.getLong("2119");
        if (endTick > newCooldowns.getLong("2119")) {
            newCooldowns.putLong("2119", endTick);
            replacement.getPersistentData().put(COOLDOWNS_KEY, newCooldowns);
        }
    }
    public static void startCooldown(ServerPlayer player, int skillId, int durationTicks) {
        if (durationTicks <= 0) return;
        CompoundTag playerData = player.getPersistentData();
        CompoundTag cooldowns = playerData.getCompound(COOLDOWNS_KEY);
        String key = Integer.toString(skillId);
        long newEnd = now(player) + durationTicks;
        long previousEnd = cooldowns.getLong(key);
        if (newEnd > previousEnd) {
            cooldowns.putLong(key, newEnd);
            playerData.put(COOLDOWNS_KEY, cooldowns);
        }
    }
    public static int getRemainingTicks(ServerPlayer player, int skillId) {
        CompoundTag cooldowns = player.getPersistentData().getCompound(COOLDOWNS_KEY);
        long end = cooldowns.getLong(Integer.toString(skillId));
        long remaining = Math.max(0L, end - now(player));
        return (int) Math.min(remaining, Integer.MAX_VALUE);
    }
    public static boolean isOnCooldown(ServerPlayer player, int skillId) {
        return getRemainingTicks(player, skillId) > 0;
    }
    public static void captureJcCooldown(ServerPlayer player, int skillId, int durationTicks) {
        // Rush and Flash Step start their own successful-action timers.
        if (skillId == 108 || skillId == HeavenlySkillSet.FLASH_ID) return;
        // Native procedure IDs are temporary; capture the corresponding Yuji skill instead.
        skillId = YujiShrineMoves.cooldownSkill(player, skillId);
        if (!isManaged(skillId) || durationTicks <= 0) return;
        CompoundTag data = player.getPersistentData();
        data.putDouble("COOLDOWN_TICKS", Math.max(data.getDouble("COOLDOWN_TICKS"), durationTicks));
        startCooldown(player, skillId, durationTicks);
    }
}
