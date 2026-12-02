package com.ghosts.abyss.vessel;

import com.ghosts.abyss.Abyss;
import net.mcreator.jujutsucraft.entity.FushiguroMegumiEntity;
import net.mcreator.jujutsucraft.entity.FushiguroMegumiShibuyaEntity;
import net.mcreator.jujutsucraft.entity.SukunaFushiguroEntity;
import net.mcreator.jujutsucraft.init.JujutsucraftModEntities;
import net.mcreator.jujutsucraft.init.JujutsucraftModItems;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.mcreator.jujutsucraft.procedures.KeyResetTechniqueOnKeyPressedProcedure;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

/** One server-side handoff; source is already restored from possession. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class MegumiTransfer {
    private static final String TRANSFERRED = "abyss_megumi_shrine_transferred";
    private static final String NPC_FINGERS = "abyss_transferred_sukuna_fingers";
    private MegumiTransfer() {}

    public static int npcFingers(LivingEntity entity) {
        if (!(entity instanceof SukunaFushiguroEntity)) return 0;
        return Math.max(0, Math.min(20, entity.getPersistentData().getInt(NPC_FINGERS)));
    }

    public static boolean hasTransferredShrine(ServerPlayer player) {
        var v = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        return v != null && v.PlayerCurseTechnique == 6D && v.BodyItem.is(JujutsucraftModItems.SUKUNA_FINGER.get())
                && v.BodyItem.getCount() > 0 && VesselAwakening.saved(player).getBoolean(TRANSFERRED);
    }

    /** Preserve the two real techniques; leave temporary cursed tools to native handling. */
    public static boolean maintainSecondary(ServerPlayer player) {
        if (!hasTransferredShrine(player)) return false;
        var v = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (v == null || temporaryTool(player, player.getMainHandItem())
                || temporaryTool(player, player.getOffhandItem())
                || player.hasEffect(JujutsucraftModMobEffects.SUKUNA_EFFECT.get())) return false;
        if (v.PlayerCurseTechnique2 != 1D) {
            v.PlayerCurseTechnique2 = 1D;
            v.SecondTechnique = false;
            v.PlayerSelectCurseTechnique = 0D;
            v.noChangeTechnique = true;
            v.syncPlayerVariables(player);
            resetWheel(player);
        }
        return true;
    }

    private static boolean temporaryTool(ServerPlayer player, ItemStack stack) {
        if (stack.isEmpty() || player.getCooldowns().isOnCooldown(stack.getItem())) return false;
        if (stack.is(JujutsucraftModItems.LOUDSPEAKER.get()))
            return !stack.getOrCreateTag().getBoolean("Used");
        return new ResourceLocation("jujutsucrafts", "cursed_sword_bracelet")
                .equals(ForgeRegistries.ITEMS.getKey(stack.getItem()));
    }

    @SubscribeEvent public static void clone(PlayerEvent.Clone event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        CompoundTag old = event.getOriginal().getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (old.getBoolean(TRANSFERRED)) VesselAwakening.saved(player).putBoolean(TRANSFERRED, true);
    }

    public static LivingEntity commit(ServerPlayer source, LivingEntity target) {
        if (source == target || !source.isAlive() || !target.isAlive() || target.isRemoved()
                || source.level() != target.level() || VesselPossession.isActive(source)
                || VesselAwakening.isAwakening(source) || VesselGhostState.hidden(source)
                || !VesselAwakening.isVessel(source)) return null;
        int fingers = VesselAwakening.fingerCount(source);
        if (fingers < 15) return null;
        if (target instanceof ServerPlayer player) return transferPlayer(source, player, fingers);
        if (target instanceof FushiguroMegumiEntity || target instanceof FushiguroMegumiShibuyaEntity)
            return transferNpc(source, target, fingers);
        return null;
    }

    private static LivingEntity transferPlayer(ServerPlayer source, ServerPlayer target, int fingers) {
        var v = target.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (v == null || target.isCreative() || target.isSpectator() || VesselPossession.isActive(target)
                || v.PlayerCurseTechnique != 6D || !v.BodyItem.isEmpty() || v.SecondTechnique || v.flag_sukuna
                || (v.PlayerCurseTechnique2 != 0D && v.PlayerCurseTechnique2 != 6D)) return null;
        double oldSecondary = v.PlayerCurseTechnique2, oldSelect = v.PlayerSelectCurseTechnique;
        boolean oldNoChange = v.noChangeTechnique;
        // Reserve recipient data before removing the source. No tick can interleave on this server thread.
        v.BodyItem = new ItemStack(JujutsucraftModItems.SUKUNA_FINGER.get(), fingers);
        v.PlayerCurseTechnique2 = 1D;
        v.SecondTechnique = true;
        v.flag_sukuna = true;
        v.PlayerSelectCurseTechnique = 0D;
        v.noChangeTechnique = true;
        VesselAwakening.saved(target).putBoolean(TRANSFERRED, true);
        if (!releaseSource(source, fingers)) {
            v.BodyItem = ItemStack.EMPTY;
            v.PlayerCurseTechnique2 = oldSecondary;
            v.SecondTechnique = false;
            v.flag_sukuna = false;
            v.PlayerSelectCurseTechnique = oldSelect;
            v.noChangeTechnique = oldNoChange;
            VesselAwakening.saved(target).remove(TRANSFERRED);
            v.syncPlayerVariables(target);
            return null;
        }
        VesselAwakening.clearCast(target);
        v.syncPlayerVariables(target);
        resetWheel(target);
        return target;
    }

    private static LivingEntity transferNpc(ServerPlayer source, LivingEntity target, int fingers) {
        if (!(target.level() instanceof ServerLevel level)) return null;
        SukunaFushiguroEntity replacement = JujutsucraftModEntities.SUKUNA_FUSHIGURO.get().create(level);
        if (replacement == null) return null;
        replacement.moveTo(target.getX(), target.getY(), target.getZ(), target.getYRot(), target.getXRot());
        replacement.setYHeadRot(target.getYHeadRot());
        replacement.setYBodyRot(target.getYRot());
        replacement.setDeltaMovement(target.getDeltaMovement());
        replacement.setPersistenceRequired();
        replacement.getPersistentData().putInt(NPC_FINGERS, fingers);
        // Use JC's native Fushiguro AI; initialize its strength at the actual finger count.
        var maxHealth = replacement.getAttribute(Attributes.MAX_HEALTH);
        if (maxHealth != null) maxHealth.setBaseValue(maxHealth.getBaseValue() * fingers / 20D);
        replacement.setHealth(Math.max(1F, replacement.getMaxHealth()
                * Math.min(1F, target.getHealth() / target.getMaxHealth())));
        replacement.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, Integer.MAX_VALUE, 10 + fingers, false, false));
        replacement.addEffect(new MobEffectInstance(JujutsucraftModMobEffects.SUKUNA_EFFECT.get(), Integer.MAX_VALUE, fingers - 1, false, false));
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            replacement.setItemSlot(slot, target.getItemBySlot(slot).copy());
        }
        if (level.getBlockCollisions(replacement, replacement.getBoundingBox()).iterator().hasNext()
                || !level.getWorldBorder().isWithinBounds(replacement.getBoundingBox())
                || !level.addFreshEntity(replacement)) {
            replacement.discard();
            return null;
        }
        if (!releaseSource(source, fingers)) {
            replacement.discard();
            return null;
        }
        // No death event, no duplicate loot, no original Megumi left behind.
        target.discard();
        return replacement;
    }

    private static boolean releaseSource(ServerPlayer source, int fingers) {
        try {
            return VesselAwakening.releaseAfterSuccessfulTransfer(source) == fingers;
        } catch (RuntimeException ex) {
            Abyss.LOGGER.error("Enchain source release encountered an error for {}", source.getUUID(), ex);
            // If the cleanup reached BodyItem removal, do not destroy the only remaining recipient copy.
            return VesselAwakening.fingerCount(source) == 0;
        }
    }

    private static void resetWheel(ServerPlayer player) {
        try {
            KeyResetTechniqueOnKeyPressedProcedure.execute(player.serverLevel(), player.getX(), player.getY(), player.getZ(), player);
        } catch (RuntimeException ex) {
            Abyss.LOGGER.error("Could not refresh Enchain recipient wheel {}", player.getUUID(), ex);
        }
    }
}
