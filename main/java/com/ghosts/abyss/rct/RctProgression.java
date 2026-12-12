package com.ghosts.abyss.rct;

import com.ghosts.abyss.AbyssGamerules;
import com.ghosts.abyss.blood.BloodConsumption;
import com.ghosts.abyss.tenshadows.RoundDeerBehavior;
import com.ghosts.abyss.vessel.VesselGhostState;
import com.ghosts.abyss.vessel.YujiProgression;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.minecraft.advancements.Advancement;
import net.minecraft.commands.Commands;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Acquisition is independent of JC's fame gamerule. One full health bar is 100 points. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class RctProgression {
    public static final double DISCOVERY_REQUIRED = 1000D;
    public static final double MASTERY_REQUIRED = 1000D;
    private static final String DISCOVERY = "abyss_rct_discovery";
    private static final String MASTERY = "abyss_rct_mastery";
    private static final ResourceLocation LEVEL_ONE = new ResourceLocation("jujutsucraft", "reverse_cursed_technique_1");
    private static final ResourceLocation LEVEL_TWO = new ResourceLocation("jujutsucraft", "reverse_cursed_technique_2");

    private RctProgression() {}

    private static CompoundTag saved(ServerPlayer player) {
        CompoundTag root = player.getPersistentData();
        if (!root.contains(Player.PERSISTED_NBT_TAG, 10)) root.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        return root.getCompound(Player.PERSISTED_NBT_TAG);
    }

    private static boolean has(ServerPlayer player, ResourceLocation id) {
        Advancement adv = player.server.getAdvancements().getAdvancement(id);
        return adv != null && player.getAdvancements().getOrStartProgress(adv).isDone();
    }

    public static int level(ServerPlayer player) {
        if (has(player, LEVEL_TWO)) return 2;
        return has(player, LEVEL_ONE) ? 1 : 0;
    }

    private static void award(ServerPlayer player, ResourceLocation id) {
        Advancement adv = player.server.getAdvancements().getAdvancement(id);
        if (adv == null) return;
        var progress = player.getAdvancements().getOrStartProgress(adv);
        for (String criterion : progress.getRemainingCriteria()) player.getAdvancements().award(adv, criterion);
    }

    private static boolean eligible(ServerPlayer player) {
        if (!player.isAlive() || player.isCreative() || player.isSpectator()
                || VesselGhostState.hidden(player) || player.getPersistentData().getBoolean("CursedSpirit")
                || !AbyssGamerules.isEnabled(player, AbyssGamerules.REVERSE_CURSED_TECHNIQUE)) return false;
        var vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        // Match the native player RCT energy eligibility; no RCT for zero/low-CE physical builds.
        return vars != null && vars.PlayerCursePowerFormer > 150D;
    }

    public static double learningMultiplier(ServerPlayer player) {
        var vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (vars == null) return 1D;
        double first = vars.PlayerCurseTechnique, second = vars.PlayerCurseTechnique2;
        if (first == 27D || second == 27D) return 3D;
        if (first == 10D || second == 10D || BloodConsumption.deathPainting(player)
                || ((first == 21D || second == 21D) && YujiProgression.paintings(player) >= 6)) return 2D;
        return 1D;
    }

    private static void advance(ServerPlayer player, String key, double required, ResourceLocation unlock, double amount) {
        if (!Double.isFinite(amount) || amount <= 0D || player.getMaxHealth() <= 0F) return;
        CompoundTag data = saved(player);
        double progress = Math.min(required, Math.max(0D, data.getDouble(key))
                + 100D * amount / player.getMaxHealth() * learningMultiplier(player));
        data.putDouble(key, progress);
        if (progress + 1e-7 >= required) award(player, unlock);
    }

    /** Only actual, surviving combat damage contributes. Environmental damage and self-costs do not. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onCombatDamage(LivingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.isCanceled()
                || !eligible(player) || level(player) != 0) return;
        Entity source = event.getSource().getEntity();
        if (!(source instanceof LivingEntity) || source == player || source.level() != player.level()
                || VesselGhostState.hidden(source)) return;
        float amount = event.getAmount();
        if (!Float.isFinite(amount) || amount <= 0F || amount >= player.getHealth()) return;
        advance(player, DISCOVERY, DISCOVERY_REQUIRED, LEVEL_ONE, amount);
    }

    /** Only the native manual self-RCT invocation, not passive/external healing. */
    public static boolean personalRct(ServerPlayer player) {
        if (!eligible(player) || RctSuppression.blocked(player) || level(player) < 1
                || RoundDeerBehavior.isAuraRct(player)
                || !player.getPersistentData().getBoolean("PRESS_M")) return false;
        var effect = player.getEffect(JujutsucraftModMobEffects.REVERSE_CURSED_TECHNIQUE.get());
        return effect != null && effect.getAmplifier() >= 0 && effect.isInfiniteDuration();
    }

    /** Called immediately after native self-healing, with its real health increase. */
    public static void recordNativeHealing(ServerPlayer player, float healthBefore) {
        float nativeAmount = player.getHealth() - healthBefore;
        if (!Float.isFinite(nativeAmount) || nativeAmount <= 0F || !player.isAlive()
                || RctSuppression.blocked(player)) return;
        float bonus = nativeAmount * (RctPoints.getEfficiencyMultiplier(player) - 1F);
        if (bonus > 0F) player.heal(bonus);
        float actual = Math.max(0F, player.getHealth() - healthBefore);
        if (actual <= 0F) return;
        if (level(player) == 1) advance(player, MASTERY, MASTERY_REQUIRED, LEVEL_TWO, actual);
        RctPoints.addHealing(player, actual);
    }

    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        CompoundTag old = event.getOriginal().getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        CompoundTag next = saved(player);
        for (String key : new String[]{DISCOVERY, MASTERY}) {
            if (old.contains(key, 99)) next.putDouble(key, old.getDouble(key));
        }
    }

    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("rctprogress").executes(ctx -> {
            ServerPlayer player = ctx.getSource().getPlayerOrException();
            int level = level(player);
            double progress = saved(player).getDouble(level == 0 ? DISCOVERY : MASTERY);
            double required = level == 0 ? DISCOVERY_REQUIRED : MASTERY_REQUIRED;
            String message = level >= 2 ? "RCT Level 2 mastered" : String.format(java.util.Locale.ROOT,
                    "RCT Level %d progress: %.1f%% (learning x%.1f)", level + 1,
                    Math.min(100D, progress * 100D / required), learningMultiplier(player));
            player.sendSystemMessage(Component.literal(message));
            return 1;
        }));
    }
}
