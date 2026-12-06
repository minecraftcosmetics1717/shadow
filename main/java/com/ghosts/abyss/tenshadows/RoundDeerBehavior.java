package com.ghosts.abyss.tenshadows;

import net.mcreator.jujutsucraft.entity.RoundDeerEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/** Deer-specific CE refund protection; shared healing lives in ShikigamiRctBehavior. */
public final class RoundDeerBehavior {
    public static final double AURA_RADIUS = 6.0D;
    public static final int OWNER_RCT_AMPLIFIER = 1;
    public static final int DEER_RCT_AMPLIFIER = 2;
    public static final int SELF_HEAL_INTERVAL = 25;
    private static final String REFUND_SNAPSHOT = "abyss_round_deer_refund_snapshot";
    private static final String BASE_CURSE_POWER = "BaseCursePower";

    private RoundDeerBehavior() {}

    public static boolean isRoundDeer(Entity entity) {
        return entity instanceof RoundDeerEntity;
    }

    /** Before JC's normal AI tick: protect its refundable CE. */
    public static void beforeNativeAI(Entity entity) {
        if (!(entity instanceof RoundDeerEntity deer) || !(deer.level() instanceof ServerLevel)) return;
        CompoundTag data = deer.getPersistentData();
        // JC's final AI block deducts 1 BaseCursePower whenever RCT is present.
        // Save only that field so the original AI, following, ritual and recall
        // behavior remain intact. An absent BaseCursePower must stay absent.
        CompoundTag snapshot = new CompoundTag();
        if (data.contains(BASE_CURSE_POWER)) {
            snapshot.put(BASE_CURSE_POWER, data.get(BASE_CURSE_POWER).copy());
        }
        data.put(REFUND_SNAPSHOT, snapshot);
    }

    /** After native AI: undo only its RCT refund deduction. */
    public static void afterNativeAI(Entity entity) {
        if (!(entity instanceof RoundDeerEntity deer) || !(deer.level() instanceof ServerLevel)) return;
        CompoundTag data = deer.getPersistentData();
        if (data.contains(REFUND_SNAPSHOT)) {
            CompoundTag snapshot = data.getCompound(REFUND_SNAPSHOT);
            if (snapshot.contains(BASE_CURSE_POWER)) {
                data.put(BASE_CURSE_POWER, snapshot.get(BASE_CURSE_POWER).copy());
            } else {
                data.remove(BASE_CURSE_POWER);
            }
            data.remove(REFUND_SNAPSHOT);
        }
    }

    /** Preserve compatibility with RctEventHandler's existing external-aura check. */
    public static boolean isAuraRct(LivingEntity entity) {
        return ShikigamiRctBehavior.isAuraRct(entity);
    }
}
