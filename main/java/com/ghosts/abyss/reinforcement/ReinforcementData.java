package com.ghosts.abyss.reinforcement;

import com.ghosts.abyss.movement.MovementReinforcement;
import com.ghosts.abyss.vessel.VesselPossession;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Server-owned purchases. Keep the tested speed level/control storage intact. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ReinforcementData {
    private static final String ROOT = "abyss_reinforcement", POINTS = "points";
    public static final int MAX_POINTS = 1_000_000;
    private static final String[] GRADES = {"sorcerer_grade_special", "sorcerer_grade_1",
            "sorcerer_grade_1_semi", "sorcerer_grade_2", "sorcerer_grade_2_semi",
            "sorcerer_grade_3", "sorcerer_grade_4"};
    private static final int[] CAPS = {20,16,12,10,8,6,4};
    private ReinforcementData() {}
    private static CompoundTag saved(Player p) {
        return p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(ROOT);
    }
    private static void write(Player p, CompoundTag data) {
        var root = p.getPersistentData();
        var persisted = root.getCompound(Player.PERSISTED_NBT_TAG);
        persisted.put(ROOT, data);
        root.put(Player.PERSISTED_NBT_TAG, persisted);
    }
    public static int points(Player p) { return Mth.clamp(saved(p).getInt(POINTS), 0, MAX_POINTS); }
    public static int level(Player p, ReinforcementStat stat) {
        if (stat == ReinforcementStat.SPEED) return MovementReinforcement.level(p);
        return Mth.clamp(saved(p).getInt(stat.key), 0, ReinforcementStat.MAX_LEVEL);
    }
    public static int cap(ServerPlayer p) {
        for (int i = 0; i < GRADES.length; i++) {
            var adv = p.server.getAdvancements().getAdvancement(new ResourceLocation("jujutsucraft", GRADES[i]));
            if (adv != null && p.getAdvancements().getOrStartProgress(adv).isDone()) return CAPS[i];
        }
        return 2;
    }
    public static boolean available(ServerPlayer p, ReinforcementStat stat) {
        return stat.implemented && !(stat == ReinforcementStat.CE_EFFICIENCY && MovementReinforcement.fullRestriction(p));
    }
    /** Trusted quest/reward API. No automatic kill or grade rewards in this stage. */
    public static void grantPoints(ServerPlayer p, int amount) {
        if (amount <= 0) return;
        var data = saved(p);
        data.putInt(POINTS, (int)Math.min(MAX_POINTS, (long)points(p) + amount));
        write(p, data);
        ReinforcementNetwork.sync(p);
    }
    public static boolean purchase(ServerPlayer p, ReinforcementStat stat) {
        if (stat == null || !p.isAlive() || p.isSpectator() || VesselPossession.isActive(p)
                || !available(p, stat) || points(p) < 1 || level(p, stat) >= cap(p)) return false;
        int next = level(p, stat) + 1;
        var data = saved(p);
        data.putInt(POINTS, points(p) - 1);
        if (stat != ReinforcementStat.SPEED) data.putInt(stat.key, next);
        write(p, data);
        if (stat == ReinforcementStat.SPEED) MovementReinforcement.setLevel(p, next);
        return true;
    }
    public static double healthBonus(ServerPlayer p) { return 2D * level(p, ReinforcementStat.HEALTH); }
    public static double attackSpeedMultiplier(ServerPlayer p) { return 1D + .02D * level(p, ReinforcementStat.ATTACK_SPEED); }
    @SubscribeEvent public static void clone(PlayerEvent.Clone e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            var prior = saved(e.getOriginal());
            if (!prior.isEmpty()) write(p, prior.copy());
        }
    }
}
