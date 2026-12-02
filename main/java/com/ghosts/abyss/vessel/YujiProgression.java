package com.ghosts.abyss.vessel;

import com.ghosts.abyss.ability.AbilityScanHandler;
import net.mcreator.jujutsucraft.init.JujutsucraftModItems;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.mcreator.jujutsucraft.procedures.ChangeTechniqueTestProcedure;
import net.mcreator.jujutsucraft.procedures.TechniqueDecideProcedure;
import net.minecraft.advancements.Advancement;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

/** Player-only Yuji progression. Do not change NPC AI or another character's CT. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class YujiProgression {
    public static final long REQUIRED_TICKS = 72_000L;
    public static final ResourceLocation ENGRAVED_SHRINE = new ResourceLocation("abyss", "engraved_shrine");
    public static final ResourceLocation FULLY_AWAKENED = new ResourceLocation("abyss", "fully_awakened_yuji");
    private static final String TIME = "abyss_yuji_containment_ticks";
    private static final String TRAINED_RELEASE = "abyss_yuji_trained_release";
    private static final ResourceLocation SUKUNA_VICTORY = new ResourceLocation("jujutsucraft", "battle_sukuna_3");
    private YujiProgression() {}

    public static long containmentTicks(ServerPlayer player) {
        return Math.max(0L, Math.min(REQUIRED_TICKS, VesselAwakening.saved(player).getLong(TIME)));
    }
    static void beginContainment(ServerPlayer player) { VesselAwakening.saved(player).putLong(TIME, 0L); }
    static void endContainment(ServerPlayer player) { VesselAwakening.saved(player).remove(TIME); }

    /** Record training status at transfer, independent of the one-hour Shrine requirement. */
    static void recordSuccessfulRelease(ServerPlayer player) {
        if (VesselAwakening.hasTraining(player)) VesselAwakening.saved(player).putBoolean(TRAINED_RELEASE, true);
    }
    public static boolean doubleBlackFlashProgression(ServerPlayer player) {
        return VesselAwakening.isItadori(player) && !VesselAwakening.isVessel(player)
                && VesselAwakening.saved(player).getBoolean(TRAINED_RELEASE)
                && VesselAwakening.hasTraining(player);
    }

    public static int paintings(ServerPlayer player) {
        var vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        return vars != null && vars.BodyItem.is(JujutsucraftModItems.DEATH_PAINTING.get())
                ? Math.min(9, vars.BodyItem.getCount()) : 0;
    }
    private static boolean has(ServerPlayer player, ResourceLocation id) {
        Advancement adv = player.server.getAdvancements().getAdvancement(id);
        return adv != null && player.getAdvancements().getOrStartProgress(adv).isDone();
    }
    public static boolean shrineAwakened(ServerPlayer player) { return has(player, ENGRAVED_SHRINE); }
    public static boolean endgameUnlocked(ServerPlayer player) { return has(player, FULLY_AWAKENED); }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)
                || !player.isAlive() || player.isSpectator()) return;
        if (VesselAwakening.isVessel(player)) {
            VesselAwakening.saved(player).putLong(TIME, Math.min(REQUIRED_TICKS, containmentTicks(player) + 1L));
        } else if (!VesselAwakening.isAwakening(player)) {
            endContainment(player);
        }
        if (VesselAwakening.isItadori(player) && player.tickCount % 20 == 0
                && paintings(player) >= 6 && has(player, SUKUNA_VICTORY)
                && !endgameUnlocked(player)) {
            VesselAwakening.award(player, FULLY_AWAKENED);
        }
    }
    @SubscribeEvent
    public static void clone(PlayerEvent.Clone event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        CompoundTag old = event.getOriginal().getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (old.getBoolean(TRAINED_RELEASE)) VesselAwakening.saved(player).putBoolean(TRAINED_RELEASE, true);
        if (old.contains(TIME)) VesselAwakening.saved(player).putLong(TIME, old.getLong(TIME));
    }

    // Addon-only attacks are absent when JujutsuCraftS is not installed.
    public static boolean listed(int slot) {
        return switch (slot) {
            case 0, 1, 2, 5, 6, 9, 12, 13, 14, 15, 17, 19, 20, 21 -> true;
            case 3, 16, 18 -> ModList.get().isLoaded("jujutsucrafts");
            default -> false;
        };
    }
    public static boolean allowed(ServerPlayer player, int slot) {
        if (!listed(slot)) return false;
        return switch (slot) {
            case 5 -> has(player, new ResourceLocation("jujutsucraft", "sorcerer_grade_4"));
            case 9, 15, 17 -> shrineAwakened(player);
            case 12, 16, 18 -> endgameUnlocked(player);
            case 13 -> paintings(player) >= 6;
            case 14 -> paintings(player) >= 3;
            case 19 -> VesselAwakening.isVessel(player);
            // Delegate domain selection and cancellation to JC's unchanged requirements.
            case 20, 21 -> !ChangeTechniqueTestProcedure.execute(player.level(), player.getX(), player.getY(), player.getZ(), player, 21, slot);
            default -> true;
        };
    }
    /** Describe one exact skill using JC's native HUD setter. */
    public static boolean describe(ServerPlayer player, int slot) {
        if (!listed(slot)) return false;
        boolean physical = slot <= 6 || slot == 21;
        boolean passive = slot == 21;
        double cost = switch (slot) {
            case 3, 5 -> 50D;
            case 6, 14 -> 100D;
            case 9 -> 100D;
            case 13, 15 -> 200D;
            case 12 -> 750D;
            case 16 -> 500D;
            case 17, 18 -> 250D;
            case 20 -> 1250D;
            default -> 0D;
        };
        String name = switch (slot) {
            case 0, 1, 2 -> Component.translatable("jujutsu.technique.attack" + (slot + 1)).getString();
            case 3 -> "Manji Kick";
            case 5 -> Component.translatable("jujutsu.technique.itadori1").getString();
            case 6 -> Component.translatable("jujutsu.technique.attack9").getString();
            case 9 -> Component.translatable("jujutsu.technique.dismantle").getString();
            case 12 -> "Divine Flame";
            case 13 -> "Piercing Blood";
            case 15 -> Component.translatable("jujutsu.technique.cleave").getString();
            case 16 -> "Were You Always This Weak?";
            case 17 -> "Soul-Cutting Dismantle";
            case 18 -> "Auto-Homing Piercing Blood";
            case 14 -> "Supernova";
            case 19 -> "Sukuna";
            case 20 -> Component.translatable(ModList.get().isLoaded("jujutsucrafts")
                    ? "jujutsu.technique.itadori20" : "effect.domain_expansion").getString();
            case 21 -> Component.translatable("jujutsu.technique.cancel_domain").getString();
            default -> "-----";
        };
        TechniqueDecideProcedure.execute(player, passive, physical, cost, 21D, slot, name);
        return true;
    }
    // Keep the execution IDs stable; only the order on the wheel changes.
    private static final int[] WHEEL_ORDER = {
            0, 1, 2, 3, 5, 6, 9, 15, 17, 12, 13, 14, 18, 16, 19, 20, 21
    };

    // Pure selection: no capability or HUD writes until a final slot is chosen.
    static int orderedSlot(int current, int direction, boolean refresh,
                           java.util.function.IntPredicate available) {
        int index = -1;
        for (int i = 0; i < WHEEL_ORDER.length; i++) {
            if (WHEEL_ORDER[i] == current) { index = i; break; }
        }
        if (index < 0) index = direction > 0 ? 0 : WHEEL_ORDER.length - 1;
        else if (!refresh) index = Math.floorMod(index + direction, WHEEL_ORDER.length);
        for (int i = 0; i < WHEEL_ORDER.length; i++, index = Math.floorMod(index + direction, WHEEL_ORDER.length)) {
            int candidate = WHEEL_ORDER[index];
            if (available.test(candidate)) return candidate;
        }
        return -1;
    }

    private static int nextSlot(ServerPlayer player) {
        var vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (vars == null) return -1;
        return orderedSlot((int) Math.round(vars.PlayerSelectCurseTechnique),
                player.isShiftKeyDown() ? -1 : 1, vars.noChangeTechnique,
                slot -> allowed(player, slot));
    }

    public static void selectNative(ServerPlayer player, int initial) {
        selectOrdered(player, initial);
    }

    /** Main selector: exactly one commit per wheel request, including a noChange refresh. */
    public static boolean selectOrdered(ServerPlayer player, int initial) {
        if (AbilityScanHandler.isPermissive()) return describe(player, initial);
        int slot = nextSlot(player);
        return slot >= 0 && describe(player, slot);
    }

    /** Prevent only the native Death Painting secondary technique, not tool-granted techniques. */
    public static boolean clearBloodSecondary(ServerPlayer player) {
        var vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (vars == null || vars.PlayerCurseTechnique != 21D || vars.PlayerCurseTechnique2 != 10D) return false;
        boolean wasSelected = vars.SecondTechnique;
        vars.PlayerCurseTechnique2 = 21D;
        vars.SecondTechnique = false;
        if (wasSelected) {
            vars.PlayerSelectCurseTechnique = 0D;
            vars.noChangeTechnique = true;
            describe(player, 0);
        }
        vars.syncPlayerVariables(player);
        return true;
    }
}
