package com.ghosts.abyss.tenshadows;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.event.PlayLevelSoundEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

/** Filter JC's old milestone sounds, leaving Abyss's new-exposure sound intact. */
@Mod.EventBusSubscriber(modid = "abyss", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class MahoragaAdaptationSounds {
    public static final ResourceLocation GACON = new ResourceLocation("jujutsucraft", "gacon");
    private static final String PREFIX = "net.mcreator.jujutsucraft.procedures.";
    private static final StackWalker WALKER = StackWalker.getInstance();

    private MahoragaAdaptationSounds() {}

    public static boolean isNativeMilestoneCall() {
        // Only called for gacon, never for the other sounds played in the game.
        return WALKER.walk(frames -> frames.anyMatch(frame -> {
            String name = frame.getClassName();
            return name.equals(PREFIX + "EntityActiveProcedure")
                    || name.equals(PREFIX + "WhenEntityAttacked1Procedure");
        }));
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLevelSound(PlayLevelSoundEvent.AtPosition event) {
        var sound = event.getSound();
        if (sound == null || !GACON.equals(ForgeRegistries.SOUND_EVENTS.getKey(sound.value()))) return;
        if (isNativeMilestoneCall()) event.setCanceled(true);
    }
}
