package com.ghosts.abyss.client;
import com.ghosts.abyss.init.JujutsuSlopEntities;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
@Mod.EventBusSubscriber(modid="abyss", bus=Mod.EventBusSubscriber.Bus.MOD, value=Dist.CLIENT)
public final class BloodBagClientRegistration {
    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers e) {
        e.registerEntityRenderer(JujutsuSlopEntities.THROWN_BLOOD_BAG.get(), c -> new ThrownItemRenderer<>(c, 1F, false));
    }
}
