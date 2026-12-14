package com.ghosts.abyss.movement;

import com.ghosts.abyss.vessel.VesselPossession;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.init.JujutsucraftModItems;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.mcreator.jujutsucraft.procedures.LogicStartPassiveProcedure;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Locale;
import java.util.UUID;

/** Server-owned walking/sprinting modifier. No vanilla base-value edits or new potion effects. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class MovementReinforcement {
    private MovementReinforcement() {}
    private static final String ROOT = "abyss_movement_reinforcement";
    private static final String LEVEL = "speed_level", CONTROL = "speed_control";
    public static final int MAX_SPEED_LEVEL = 20, CONTROL_STEP = 5;
    public static final double SPEED_PER_LEVEL = .05D;
    public static final double ORDINARY = 1D, YUJI = 1.30D, GOJO = 1.50D,
            SUKUNA = 1.40D, KASHIMO = 1.50D, PROJECTION = 1.80D,
            SEMI_RESTRICTION = 1.20D, FULL_RESTRICTION = 2.25D;
    public static final double RED_SCALE = 1.25D, JACKPOT = 1.25D, AMBER = 1.40D,
            TOJI_CLOUD = 1.13D;
    private static final UUID MODIFIER = UUID.fromString("4689b6c3-7cdd-4712-8ada-28801331b29c");
    private static final UUID OLD_KASHIMO = UUID.fromString("6a1b2c3d-4e5f-6a7b-8c9d-0e1f2a3b4c5d");
    private static final UUID OLD_CLOUD = UUID.fromString("7f38da64-6cfa-4d1d-91b4-123456789abc");

    /** Called only by the selected native passive-effect redirects. */
    public static boolean addNativePassiveEffect(LivingEntity receiver, MobEffectInstance effect) {
        if (receiver instanceof ServerPlayer && effect.getEffect() == MobEffects.MOVEMENT_SPEED) return false;
        return receiver.addEffect(effect);
    }

    private static CompoundTag saved(Player player) {
        return player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(ROOT);
    }
    private static void write(Player player, CompoundTag data) {
        CompoundTag persistent = player.getPersistentData();
        CompoundTag persisted = persistent.getCompound(Player.PERSISTED_NBT_TAG);
        persisted.put(ROOT, data);
        persistent.put(Player.PERSISTED_NBT_TAG, persisted);
    }
    public static int level(Player player) {
        return Mth.clamp(saved(player).getInt(LEVEL), 0, MAX_SPEED_LEVEL);
    }
    public static int control(Player player) {
        CompoundTag data = saved(player);
        return data.contains(CONTROL, Tag.TAG_ANY_NUMERIC) ? Mth.clamp(data.getInt(CONTROL), 0, 100) : 100;
    }
    /** Trusted server API for a future reinforcement purchase or quest reward. */
    public static void setLevel(ServerPlayer player, int level) {
        CompoundTag data = saved(player);
        data.putInt(LEVEL, Mth.clamp(level, 0, MAX_SPEED_LEVEL));
        write(player, data);
        apply(player);
    }
    public static boolean canControl(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && !VesselPossession.isActive(player);
    }
    public static void scroll(ServerPlayer player, int direction) {
        if (!canControl(player) || (direction != -1 && direction != 1)) return;
        CompoundTag data = saved(player);
        int next = Mth.clamp(control(player) + direction * CONTROL_STEP, 0, 100);
        data.putInt(CONTROL, next);
        write(player, data);
        apply(player);
        feedback(player);
    }
    public static boolean fullRestriction(ServerPlayer player) {
        var vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (vars == null || vars.PlayerCurseTechnique == 0D || vars.PlayerCursePowerFormer != 0D) return false;
        var physical = player.getEffect(JujutsucraftModMobEffects.PHYSICAL_GIFTED_EFFECT.get());
        return vars.PlayerCurseTechnique < 0D || (physical != null && physical.getAmplifier() >= 4);
    }
    public static double innate(ServerPlayer player) {
        var vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (vars == null || vars.PlayerCurseTechnique == 0D) return ORDINARY;
        if (fullRestriction(player)) return FULL_RESTRICTION;
        double primary = vars.PlayerCurseTechnique;
        double active = vars.SecondTechnique ? vars.PlayerCurseTechnique2 : primary;
        double speed = ORDINARY;
        // Yuji's physical gifts belong to the body; selecting a secondary skill does not remove them.
        if (primary == 21D || active == 21D) speed = Math.max(speed, YUJI);
        if (active == 2D) speed = Math.max(speed, GOJO);
        if (active == 1D || player.hasEffect(JujutsucraftModMobEffects.SUKUNA_EFFECT.get())) speed = Math.max(speed, SUKUNA);
        if (active == 7D) speed = Math.max(speed, KASHIMO);
        // Preserve JC's passive availability gate until Projection Sorcery is reworked.
        if (active == 19D && LogicStartPassiveProcedure.execute(player)) speed = Math.max(speed, PROJECTION);
        if (vars.PlayerCursePowerFormer > 0D && vars.PlayerCursePowerFormer < 100D
                && player.hasEffect(JujutsucraftModMobEffects.PHYSICAL_GIFTED_EFFECT.get())) {
            speed = Math.max(speed, SEMI_RESTRICTION);
        }
        return speed;
    }
    public static double temporary(ServerPlayer player) {
        double bonus = 1D;
        var red = player.getEffect(JujutsucraftModMobEffects.DEATH_PAINTING_BLOOD.get());
        if (red != null && red.getAmplifier() > 0) bonus = Math.max(bonus, RED_SCALE);
        if (player.hasEffect(JujutsucraftModMobEffects.JACKPOT.get())) bonus = Math.max(bonus, JACKPOT);
        if (player.hasEffect(JujutsucraftModMobEffects.MYTHICAL_BEAST_AMBER_EFFECT.get())) bonus = Math.max(bonus, AMBER);
        var vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (vars != null && vars.PlayerCurseTechnique == -1D) {
            var stack = player.getMainHandItem();
            var id = ForgeRegistries.ITEMS.getKey(stack.getItem());
            if (stack.is(JujutsucraftModItems.PLAYFUL_CLOUD.get()) || (id != null
                    && "sharpened_playful_cloud".equals(id.getPath())
                    && ("jujutsucraftv".equals(id.getNamespace()) || "jujutsucrafts".equals(id.getNamespace())))) {
                bonus *= TOJI_CLOUD;
            }
        }
        return bonus;
    }
    public static double maximum(ServerPlayer player) {
        return innate(player) * (1D + level(player) * SPEED_PER_LEVEL) * temporary(player);
    }
    /** Control scales the available BONUS, not the vanilla base or outside modifiers. */
    public static double current(ServerPlayer player) {
        return 1D + (maximum(player) - 1D) * control(player) / 100D;
    }
    public static void apply(ServerPlayer player) {
        var attr = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (attr == null) return;
        // These two legacy Abyss modifiers are replaced, not stacked with the new system.
        if (attr.getModifier(OLD_KASHIMO) != null) attr.removeModifier(OLD_KASHIMO);
        if (attr.getModifier(OLD_CLOUD) != null) attr.removeModifier(OLD_CLOUD);
        double amount = canControl(player) ? current(player) - 1D : 0D;
        var old = attr.getModifier(MODIFIER);
        if (old != null && Math.abs(old.getAmount() - amount) < 1E-8D) return;
        if (old != null) attr.removeModifier(MODIFIER);
        if (Math.abs(amount) > 1E-8D) attr.addTransientModifier(new AttributeModifier(
                MODIFIER, "Abyss movement reinforcement", amount, AttributeModifier.Operation.MULTIPLY_TOTAL));
    }
    public static void feedback(ServerPlayer player) {
        int percent = control(player);
        String bar = "■".repeat(percent / 5) + "□".repeat(20 - percent / 5);
        player.displayClientMessage(Component.literal(String.format(Locale.ROOT,
                "§bSpeed Control §f%d%% §8[%s] §f%.2f× / %.2f×", percent, bar, current(player), maximum(player))), true);
    }
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player instanceof ServerPlayer player) apply(player);
    }
    @SubscribeEvent
    public static void clone(PlayerEvent.Clone event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        CompoundTag prior = saved(event.getOriginal());
        if (!prior.isEmpty()) write(player, prior.copy());
    }
    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) apply(player);
    }
    @SubscribeEvent
    public static void respawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) apply(player);
    }
    @SubscribeEvent
    public static void changeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) apply(player);
    }
}
