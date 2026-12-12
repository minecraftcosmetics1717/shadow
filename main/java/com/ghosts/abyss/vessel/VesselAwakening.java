package com.ghosts.abyss.vessel;

import com.ghosts.abyss.ability.CursedTechniqueEvents;
import com.ghosts.abyss.domain.core.DomainDimension;
import com.ghosts.abyss.domain.core.DomainInstanceManager;
import com.ghosts.abyss.domain.open.OpenDomainLifecycle;
import com.ghosts.abyss.technique.TechniqueIds;
import net.mcreator.jujutsucraft.entity.TodoAoiEntity;
import net.mcreator.jujutsucraft.init.JujutsucraftModItems;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.init.JujutsucraftModSounds;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.mcreator.jujutsucraft.procedures.AdvancementItadoriProcedure;
import net.mcreator.jujutsucraft.procedures.KeyResetTechniqueOnKeyPressedProcedure;
import net.minecraft.advancements.Advancement;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.items.ItemHandlerHelper;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Persistent vessel awakening. The separate possession body manages its own test timer. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class VesselAwakening {
    public static final int ITADORI = 21;
    public static final int AWAKEN_TICKS = 100;
    // Slowness VI: 90% movement-speed reduction without a zero-speed modifier.
    private static final int AWAKEN_SLOWNESS_AMPLIFIER = 5;
    private static final String REMAINING = "abyss_vessel_awakening_ticks";
    private static final String VESSEL = "abyss_sukuna_vessel";
    private static final ResourceLocation TRAINING = new ResourceLocation("abyss", "todo_black_flash_training");
    private static final Set<UUID> AWAKEN_EFFECTS_APPLIED = new HashSet<>();
    private VesselAwakening() {}

    static CompoundTag saved(ServerPlayer player) {
        CompoundTag data = player.getPersistentData();
        if (!data.contains(Player.PERSISTED_NBT_TAG, 10)) {
            data.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        }
        return data.getCompound(Player.PERSISTED_NBT_TAG);
    }

    public static boolean isAwakening(ServerPlayer player) {
        return saved(player).getInt(REMAINING) > 0;
    }

    public static boolean isItadori(ServerPlayer player) {
        var vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        return vars != null && vars.PlayerCurseTechnique == ITADORI;
    }

    public static int fingerCount(ServerPlayer player) {
        var vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        return vars != null && vars.BodyItem.is(JujutsucraftModItems.SUKUNA_FINGER.get())
                ? Math.min(20, vars.BodyItem.getCount()) : 0;
    }

    public static boolean isVessel(ServerPlayer player) {
        return isItadori(player) && fingerCount(player) > 0;
    }

    /** Called by the future transfer transaction after the recipient has accepted Sukuna.
     * The source must still hold the fingers and must have finished active possession.
     * Returns the removed finger count (0 means the source was not eligible).
     */
    public static int releaseAfterSuccessfulTransfer(ServerPlayer player) {
        if (!isVessel(player) || isAwakening(player) || VesselPossession.isActive(player)) return 0;
        var vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (vars == null) return 0;
        int fingers = fingerCount(player);
        if (YujiProgression.containmentTicks(player) >= YujiProgression.REQUIRED_TICKS) {
            award(player, YujiProgression.ENGRAVED_SHRINE);
        }
        YujiProgression.recordSuccessfulRelease(player);
        vars.BodyItem = ItemStack.EMPTY;
        com.ghosts.abyss.combat.CombatTraits.recordSuccessfulTransfer(player);
        vars.flag_sukuna = false;
        vars.PlayerCurseTechnique2 = ITADORI;
        vars.SecondTechnique = false;
        vars.PlayerSelectCurseTechnique = 0;
        vars.noChangeTechnique = true;
        saved(player).remove(VESSEL);
        YujiProgression.endContainment(player);
        clearCast(player);
        vars.syncPlayerVariables(player);
        KeyResetTechniqueOnKeyPressedProcedure.execute(player.serverLevel(), player.getX(), player.getY(), player.getZ(), player);
        return fingers;
    }

    public static boolean hasTraining(ServerPlayer player) {
        Advancement adv = player.server.getAdvancements().getAdvancement(TRAINING);
        return isItadori(player) && adv != null && player.getAdvancements().getOrStartProgress(adv).isDone();
    }

    static void award(ServerPlayer player, ResourceLocation id) {
        Advancement adv = player.server.getAdvancements().getAdvancement(id);
        if (adv != null) {
            for (String criterion : player.getAdvancements().getOrStartProgress(adv).getRemainingCriteria()) {
                player.getAdvancements().award(adv, criterion);
            }
        }
    }

    private static void refund(ServerPlayer player, String message) {
        if (!player.isCreative()) {
            ItemHandlerHelper.giveItemToPlayer(player, new ItemStack(JujutsucraftModItems.SUKUNA_FINGER.get()));
        }
        player.sendSystemMessage(Component.literal(message));
    }

    /** Called AFTER vanilla consumes the food. Return true to skip the original JC procedure. */
    public static boolean onFingerConsumed(ServerPlayer player) {
        var vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (vars == null) return false;
        boolean starter = vars.PlayerCurseTechnique == TechniqueIds.NO_INNATE_TECHNIQUE
                || vars.PlayerCurseTechnique == ITADORI;
        boolean existingVessel = isVessel(player);
        if (!starter && !existingVessel) return false;

        if (!player.isAlive() || player.isSpectator() || isAwakening(player)
                || player.level().dimension().equals(DomainDimension.ID)
                || DomainInstanceManager.getByOwner(player.getUUID()) != null
                || OpenDomainLifecycle.isActive(player.getUUID())
                || player.hasEffect(JujutsucraftModMobEffects.DOMAIN_EXPANSION.get())
                || player.hasEffect(JujutsucraftModMobEffects.SUKUNA_EFFECT.get())) {
            refund(player, "You cannot absorb a finger right now.");
            return true;
        }

        if (existingVessel) {
            if (!vars.BodyItem.isEmpty() && !vars.BodyItem.is(JujutsucraftModItems.SUKUNA_FINGER.get())) {
                refund(player, "Your existing vessel item prevents absorbing another finger.");
                return true;
            }
            int count = fingerCount(player);
            if (count >= 20) {
                refund(player, "You have already absorbed twenty fingers.");
                return true;
            }
            vars.BodyItem = new ItemStack(JujutsucraftModItems.SUKUNA_FINGER.get(), count + 1);
            saved(player).putBoolean(VESSEL, true);
            vars.syncPlayerVariables(player);
            player.sendSystemMessage(Component.literal("Sukuna's fingers: " + (count + 1) + "/20"));
            return true;
        }

        if (vars.SecondTechnique || (vars.PlayerCurseTechnique2 != 0 && vars.PlayerCurseTechnique2 != vars.PlayerCurseTechnique)
                || !vars.BodyItem.isEmpty() || vars.PlayerCursePowerFormer <= 0
                || player.getPersistentData().getBoolean("jujutsuslop_absorbed_active")
                || storedTechnique(player, "jujutsuslop_secondary_ct")
                || storedTechnique(player, "jujutsuslop_original_ct")) {
            refund(player, "You cannot become Sukuna's vessel with your current abilities.");
            return true;
        }
        if (player.server.getAdvancements().getAdvancement(new ResourceLocation("jujutsucraft", "skill_itadori")) == null) {
            refund(player, "The required Itadori advancement is missing.");
            return true;
        }
        saved(player).putInt(REMAINING, AWAKEN_TICKS);
        clearCast(player);
        player.stopRiding();
        applyAwakeningEffects(player, AWAKEN_TICKS);
        // Play once, privately to the awakening player. Do not replay on reconnect.
        player.playNotifySound(JujutsucraftModSounds.DEVIL_LAUGH.get(), SoundSource.PLAYERS, 1.0F, 2.0F);
        return true;
    }

    private static boolean storedTechnique(ServerPlayer player, String key) {
        return player.getPersistentData().contains(key) && player.getPersistentData().getDouble(key) >= 0;
    }

    public static void clearCast(ServerPlayer player) {
        player.getPersistentData().putDouble("skill", 0);
        player.getPersistentData().putBoolean("PRESS_Z", false);
        player.removeEffect(JujutsucraftModMobEffects.CURSED_TECHNIQUE.get());
    }

    private static void applyAwakeningEffects(ServerPlayer player, int ticks) {
        AWAKEN_EFFECTS_APPLIED.add(player.getUUID());
        player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, ticks, 0, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, ticks, 0, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks, AWAKEN_SLOWNESS_AMPLIFIER, false, false));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        // Keep native possession off the real player: the proxy owns the possession.
        if (isItadori(player) && player.hasEffect(JujutsucraftModMobEffects.SUKUNA_EFFECT.get())) {
            player.removeEffect(JujutsucraftModMobEffects.SUKUNA_EFFECT.get());
        }
        int left = saved(player).getInt(REMAINING);
        if (left <= 0 || !player.isAlive() || player.isSpectator()) return;
        var vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (vars == null) return;
        if ((vars.PlayerCurseTechnique != TechniqueIds.NO_INNATE_TECHNIQUE
                && vars.PlayerCurseTechnique != ITADORI) || !vars.BodyItem.isEmpty()) {
            saved(player).remove(REMAINING);
            AWAKEN_EFFECTS_APPLIED.remove(player.getUUID());
            refund(player, "Vessel awakening was interrupted by a technique or body-item change.");
            return;
        }
        // Resume the remaining effects after reconnect/clone, without pinning position.
        if (!AWAKEN_EFFECTS_APPLIED.contains(player.getUUID())) {
            applyAwakeningEffects(player, left);
        }
        if (--left > 0) {
            saved(player).putInt(REMAINING, left);
            return;
        }
        saved(player).remove(REMAINING);
        AWAKEN_EFFECTS_APPLIED.remove(player.getUUID());
        double oldCE = vars.PlayerCursePower;
        vars.PlayerCurseTechnique = ITADORI;
        vars.PlayerCurseTechnique2 = ITADORI;
        vars.SecondTechnique = false;
        vars.BodyItem = new ItemStack(JujutsucraftModItems.SUKUNA_FINGER.get());
        YujiProgression.beginContainment(player);
        vars.PlayerCharge = 0;
        vars.PlayerSelectCurseTechnique = 0;
        vars.noChangeTechnique = true;
        saved(player).putBoolean(VESSEL, true);
        clearCast(player);
        vars.syncPlayerVariables(player);
        // JC grants the base advancement and its normal grade-dependent Divergent Fist.
        AdvancementItadoriProcedure.execute(player);
        // JC's native finger procedure also grants this advancement.
        award(player, new ResourceLocation("jujutsucraft", "observation_of_the_soul"));
        vars.PlayerCursePower = Math.max(0, Math.min(oldCE, vars.PlayerCursePowerMAX));
        vars.PlayerSelectCurseTechnique = 0;
        vars.noChangeTechnique = true;
        vars.syncPlayerVariables(player);
        CursedTechniqueEvents.initializePlayer(player);
        KeyResetTechniqueOnKeyPressedProcedure.execute(player.serverLevel(), player.getX(), player.getY(), player.getZ(), player);
        player.sendSystemMessage(Component.literal("Sukuna's fingers: 1/20"));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onEffectApplicable(MobEffectEvent.Applicable event) {
        // The proxy controls possession; do not give the original player native Sukuna control.
        if (event.getEntity() instanceof ServerPlayer player && isItadori(player)
                && event.getEffectInstance().getEffect() == JujutsucraftModMobEffects.SUKUNA_EFFECT.get()) {
            event.setResult(Event.Result.DENY);
        }
    }

    @SubscribeEvent public static void onUse(LivingEntityUseItemEvent.Start e) {
        if (e.getEntity() instanceof ServerPlayer p && isAwakening(p)) e.setCanceled(true);
    }
    @SubscribeEvent public static void onAttack(AttackEntityEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && isAwakening(p)) e.setCanceled(true);
    }
    @SubscribeEvent public static void onLeftClick(PlayerInteractEvent.LeftClickBlock e) {
        if (e.getEntity() instanceof ServerPlayer p && isAwakening(p)) e.setCanceled(true);
    }
    @SubscribeEvent public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock e) {
        if (e.getEntity() instanceof ServerPlayer p && isAwakening(p)) e.setCanceled(true);
    }
    @SubscribeEvent public static void onRightClickItem(PlayerInteractEvent.RightClickItem e) {
        if (e.getEntity() instanceof ServerPlayer p && isAwakening(p)) e.setCanceled(true);
    }
    @SubscribeEvent public static void onSpecificInteract(PlayerInteractEvent.EntityInteractSpecific e) {
        if (e.getEntity() instanceof ServerPlayer p && isAwakening(p)) e.setCanceled(true);
    }
    @SubscribeEvent public static void onInteract(PlayerInteractEvent.EntityInteract e) {
        if (!(e.getEntity() instanceof ServerPlayer player)) return;
        if (isAwakening(player)) { e.setCanceled(true); return; }
        if (e.getHand() != InteractionHand.MAIN_HAND || !player.isAlive() || player.isSpectator()
                || !(e.getTarget() instanceof TodoAoiEntity) || !e.getTarget().isAlive()
                || !isItadori(player) || hasTraining(player)) return;
        award(player, TRAINING);
    }
    @SubscribeEvent public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        AWAKEN_EFFECTS_APPLIED.remove(e.getEntity().getUUID());
    }
    @SubscribeEvent public static void onClone(PlayerEvent.Clone e) {
        AWAKEN_EFFECTS_APPLIED.remove(e.getOriginal().getUUID());
        if (e.getEntity() instanceof ServerPlayer player) {
            CompoundTag old = e.getOriginal().getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
            if (old.getInt(REMAINING) > 0) saved(player).putInt(REMAINING, old.getInt(REMAINING));
            if (old.getBoolean(VESSEL)) saved(player).putBoolean(VESSEL, true);
        }
    }
}
