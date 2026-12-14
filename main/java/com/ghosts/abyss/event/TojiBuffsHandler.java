package com.ghosts.abyss.event;

import net.mcreator.jujutsucraft.init.JujutsucraftModItems;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.registries.ForgeRegistries;

/** Retain the existing non-movement Toji bonuses. Speed is now owned by MovementReinforcement. */
@EventBusSubscriber(modid = "abyss")
public class TojiBuffsHandler {
    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.player.level().isClientSide()) return;
        event.player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).ifPresent(ctData -> {
            if (ctData.PlayerCurseTechnique != -1.0) return;
            if (event.player.isShiftKeyDown()) {
                event.player.heal(0.2F);
                event.player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 20, 1, true, false));
                event.player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 2, 0, true, false));
            }
            if (event.player.getHealth() <= event.player.getMaxHealth() / 2.0F) {
                int strengthLevel = (int)(event.player.getMaxHealth() - event.player.getHealth());
                event.player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 60, strengthLevel, true, false));
            }
            ItemStack mainHandItem = event.player.getMainHandItem();
            ResourceLocation itemRegistryName = ForgeRegistries.ITEMS.getKey(mainHandItem.getItem());
            boolean holdingPlayfulCloud = mainHandItem.is(JujutsucraftModItems.PLAYFUL_CLOUD.get()) ||
                    (itemRegistryName != null && itemRegistryName.toString().equals("jujutsucraftv:sharpened_playful_cloud"));
            if (holdingPlayfulCloud) event.player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 20, 10, true, false));
        });
    }
}
