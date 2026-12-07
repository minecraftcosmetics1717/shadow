package com.ghosts.abyss.optimization.slash;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Load small slash textures before a cast, spread over client ticks after joining. */
@Mod.EventBusSubscriber(modid = "abyss", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class SlashTextureWarmup {
    private static final ResourceLocation[] TEXTURES = {
            new ResourceLocation("jujutsucraft", "textures/entities/slash_sukuna.png"),
            new ResourceLocation("jujutsucraft", "textures/entities/slash_sukuna2.png"),
            new ResourceLocation("jujutsucraft", "textures/entities/slash_black.png"),
            new ResourceLocation("jujutsucraft", "textures/entities/slash_white.png"),
            new ResourceLocation("jujutsucraft", "textures/entities/slash_red.png"),
            new ResourceLocation("jujutsucraft", "textures/entities/slash_blue.png"),
            new ResourceLocation("jujutsucrafts", "textures/slash_itadori.png"),
            new ResourceLocation("jujutsucrafts", "textures/slash_itadori2.png")
    };
    private static int delay, next;
    private SlashTextureWarmup() {}

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            delay = 0;
            next = 0;
            return;
        }
        if (next >= TEXTURES.length) return;
        if (delay < 20) { delay++; return; }
        ResourceLocation id = TEXTURES[next++];
        // JC-S is optional. Do not request a missing texture when it is absent.
        if (mc.getResourceManager().getResource(id).isPresent()) {
            mc.getTextureManager().getTexture(id).getId();
        }
    }
}
