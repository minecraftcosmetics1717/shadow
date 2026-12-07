package com.ghosts.abyss.client;

import com.ghosts.abyss.tenshadows.MahoragaAdaptationSounds;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** JC can also play its milestone sound directly on the logical client. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class MahoragaAdaptationClientSounds {
    private MahoragaAdaptationClientSounds() {}

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLocalSound(PlaySoundEvent event) {
        var sound = event.getOriginalSound();
        if (!MahoragaAdaptationSounds.GACON.equals(sound.getLocation())) return;
        if (MahoragaAdaptationSounds.isNativeMilestoneCall()) event.setSound(null);
    }
}
