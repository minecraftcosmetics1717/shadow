package com.ghosts.abyss.domain.surehit;

import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.minecraft.advancements.Advancement;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

/** Permanent learning and practical experience; separate from barrier refinement. */
@Mod.EventBusSubscriber(modid="abyss", bus=Mod.EventBusSubscriber.Bus.FORGE)
public final class SimpleDomainMastery {
    public static final int REQUIRED_OBSERVATIONS = 10;
    public static final int REQUIRED_EFFICIENCY = 10;
    public static final int REQUIRED_PRESSURE_TICKS = 20 * 60;
    public static final double OBSERVATION_RADIUS = 16D;
    private static final long OBSERVATION_INTERVAL = 200L;
    private static final String KEY = "abyss_simple_domain_mastery";
    private static final ResourceLocation NATIVE_UNLOCK = new ResourceLocation("jujutsucraft", "mastery_simple_domain");
    private SimpleDomainMastery() {}

    private static CompoundTag read(ServerPlayer p) {
        return p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(KEY);
    }
    private static void write(ServerPlayer p, CompoundTag progress) {
        CompoundTag root = p.getPersistentData();
        CompoundTag saved = root.getCompound(Player.PERSISTED_NBT_TAG);
        saved.put(KEY, progress);
        root.put(Player.PERSISTED_NBT_TAG, saved);
    }
    public static boolean eligible(ServerPlayer p) {
        return p.isAlive() && !p.isSpectator() && p.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY)
                .map(v -> v.PlayerCurseTechnique != 0D && v.PlayerCursePowerFormer > 50D).orElse(false);
    }
    private static Advancement advancement(ServerPlayer p) {
        return p.server.getAdvancements().getAdvancement(NATIVE_UNLOCK);
    }
    private static boolean nativeLearned(ServerPlayer p) {
        Advancement a = advancement(p);
        return a != null && p.getAdvancements().getOrStartProgress(a).isDone();
    }
    public static boolean learned(ServerPlayer p) {
        return read(p).getBoolean("learned");
    }
    public static void syncNativeUnlock(ServerPlayer p) {
        Advancement a = advancement(p);
        if (a == null) return;
        var progress = p.getAdvancements().getOrStartProgress(a);
        // Snapshot: awarding a criterion mutates the advancement progress.
        java.util.List<String> remaining = new java.util.ArrayList<>();
        progress.getRemainingCriteria().forEach(remaining::add);
        for (String criterion : remaining) p.getAdvancements().award(a, criterion);
    }
    /** Also the single learning entry point for a future instructor vow. */
    public static boolean learn(ServerPlayer p) {
        if (!eligible(p)) return false;
        CompoundTag data = read(p);
        if (learned(p)) return false;
        data.putBoolean("learned", true);
        write(p, data);
        syncNativeUnlock(p);
        p.displayClientMessage(Component.literal("Simple Domain learned! You must remain in place until you master it."), false);
        return true;
    }
    public static int observations(ServerPlayer p) {
        return Math.max(0, Math.min(REQUIRED_OBSERVATIONS, read(p).getInt("observations")));
    }
    public static int pressureTicks(ServerPlayer p) {
        return Math.max(0, Math.min(REQUIRED_PRESSURE_TICKS, read(p).getInt("pressure_ticks")));
    }
    public static boolean mastered(ServerPlayer p) { return learned(p) && pressureTicks(p) >= REQUIRED_PRESSURE_TICKS; }
    public static boolean mobile(LivingEntity e) {
        if (e instanceof ServerPlayer p) return mastered(p);
        ResourceLocation id = ForgeRegistries.ENTITY_TYPES.getKey(e.getType());
        return id != null && id.getNamespace().equals("jujutsucraft") && switch (id.getPath()) {
            case "gojo_satoru", "kusakabe_atsuya" -> true;
            default -> false;
        };
    }
    /** One successful, newly established ring is one opportunity to learn. */
    public static void observeCast(LivingEntity caster) {
        if (!(caster.level() instanceof ServerLevel level)) return;
        long now = level.getServer().overworld().getGameTime();
        for (ServerPlayer p : level.getEntitiesOfClass(ServerPlayer.class,
                caster.getBoundingBox().inflate(OBSERVATION_RADIUS), SimpleDomainMastery::eligible)) {
            if (p == caster || learned(p) || p.distanceToSqr(caster) > OBSERVATION_RADIUS * OBSERVATION_RADIUS
                    || !p.hasLineOfSight(caster)) continue;
            Vec3 toward = caster.getEyePosition().subtract(p.getEyePosition());
            if (toward.lengthSqr() > .01D && p.getViewVector(1F).dot(toward.normalize()) < .65D) continue;
            CompoundTag data = read(p);
            if (data.contains("last_observation") && now - data.getLong("last_observation") < OBSERVATION_INTERVAL) continue;
            int count = Math.min(REQUIRED_OBSERVATIONS, observations(p) + 1);
            data.putInt("observations", count);
            data.putLong("last_observation", now);
            write(p, data);
            tryLearn(p);
        }
    }
    public static void tryLearn(ServerPlayer p) {
        if (eligible(p) && !learned(p) && observations(p) >= REQUIRED_OBSERVATIONS
                && com.ghosts.abyss.reinforcement.ReinforcementData.level(p, com.ghosts.abyss.reinforcement.ReinforcementStat.CE_EFFICIENCY) >= REQUIRED_EFFICIENCY) learn(p);
    }
    // Native expanded New Shadow Style and addon-provided Simple Domain casts
    // that do not go through the ordinary ring controller still count once.
    private static final java.util.Map<LivingEntity, Boolean> NATIVE_CASTS = new java.util.WeakHashMap<>();
    private static final net.minecraft.tags.TagKey<net.minecraft.world.entity.EntityType<?>> BASKET =
            net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE,
                    new ResourceLocation("jujutsucraft", "can_use_hollow_wicker_basket"));
    @SubscribeEvent public static void nativeNpcCast(net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent event) {
        LivingEntity caster = event.getEntity();
        if (!(caster instanceof net.minecraft.world.entity.Mob) || !(caster.level() instanceof ServerLevel)) return;
        if (!SimpleDomainController.nativeCast(caster)) { NATIVE_CASTS.remove(caster); return; }
        if (NATIVE_CASTS.put(caster, true) == null && !SimpleDomainController.managesNpc(caster)
                && !caster.getType().is(BASKET) && caster.isAlive()) observeCast(caster);
    }
        /** Called at most once per tick, only while a valid ring withstands hostile domain pressure. */
    static void practice(ServerPlayer p) {
        if (!eligible(p) || !learned(p) || mastered(p)) return;
        CompoundTag data = read(p);
        int ticks = Math.min(REQUIRED_PRESSURE_TICKS, pressureTicks(p) + 1);
        data.putBoolean("learned", true);
        data.putInt("pressure_ticks", ticks);
        write(p, data);
        if (ticks == REQUIRED_PRESSURE_TICKS) {
            p.displayClientMessage(Component.literal("Simple Domain mastered! Your next cast can move with you."), false);
        } else if (ticks % 200 == 0) {
            p.displayClientMessage(Component.literal("Simple Domain mastery: " + (ticks / 20) + "/" + (REQUIRED_PRESSURE_TICKS / 20) + " seconds"), true);
        }
    }
    @SubscribeEvent public static void commands(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("abysssimpledomainmastery").executes(ctx -> {
            ServerPlayer p = ctx.getSource().getPlayerOrException();
            String status = mastered(p) ? "Mastered (mobile)" : learned(p) ? "Learned (stationary)" : "Unlearned";
            p.sendSystemMessage(Component.literal("Simple Domain: " + status
                    + " | Observations: " + observations(p) + "/" + REQUIRED_OBSERVATIONS
                    + " | Mastery: " + (pressureTicks(p) / 20) + "/" + (REQUIRED_PRESSURE_TICKS / 20) + " seconds"));
            return 1;
        }));
    }
    @SubscribeEvent public static void clone(PlayerEvent.Clone e) {
        if (!(e.getOriginal() instanceof ServerPlayer old) || !(e.getEntity() instanceof ServerPlayer p)) return;
        CompoundTag data = read(old).copy();
        if (learned(old)) data.putBoolean("learned", true);
        write(p, data);
    }
    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) migrate(p);
    }
    /** One-time migration of the old native unlock; later native grants alone cannot bypass learning. */
    public static void migrate(ServerPlayer p) {
        CompoundTag data = read(p);
        if (!data.getBoolean("requirements_v2")) {
            if (nativeLearned(p)) data.putBoolean("learned", true);
            data.putBoolean("requirements_v2", true);
            write(p, data);
        }
        if (learned(p) && !nativeLearned(p)) syncNativeUnlock(p);
    }
    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && learned(p)) syncNativeUnlock(p);
    }
}
