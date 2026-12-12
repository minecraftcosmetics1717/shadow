package com.ghosts.abyss.client.combat;

import com.mojang.blaze3d.platform.InputConstants;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/** Registers the combat test toggle and persistent block key, plus the block animation layer. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class CombatAnimationSetup {
    public static final ResourceLocation LAYER = new ResourceLocation("abyss", "combat_preview");
    public static final KeyMapping PREVIEW = new KeyMapping("Abyss: Combat animation preview", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, -1, "key.categories.abyss");
    public static final KeyMapping BLOCK = new KeyMapping("Abyss: Preview block", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, -1, "key.categories.abyss");
    private CombatAnimationSetup() {}

    @SubscribeEvent
    public static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(PREVIEW);
        event.register(BLOCK);
    }

    @SubscribeEvent
    public static void clientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(
                LAYER, 2100, player -> new ModifierLayer<>()));
    }
}
