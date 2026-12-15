package com.ghosts.abyss.client.domain;
import com.ghosts.abyss.domain.surehit.FallingBlossomNetwork;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
@Mod.EventBusSubscriber(modid="abyss",value=Dist.CLIENT,bus=Mod.EventBusSubscriber.Bus.FORGE)
public final class FallingBlossomInput {
    public static final KeyMapping KEY=new KeyMapping("Falling Blossom Emotion",KeyConflictContext.IN_GAME,InputConstants.Type.KEYSYM,-1,"key.categories.abyss");
    private static boolean down;
    @Mod.EventBusSubscriber(modid="abyss",value=Dist.CLIENT,bus=Mod.EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        @SubscribeEvent public static void register(RegisterKeyMappingsEvent e){e.register(KEY);}
    }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e){
        if(e.phase!=TickEvent.Phase.END)return;
        var mc=Minecraft.getInstance();boolean now=KEY.isDown();
        boolean clicked=false;while(KEY.consumeClick())clicked=true;
        // A quick press and release between ticks is still a press; repeats while held are ignored.
        if((now||clicked)&&!down&&mc.player!=null&&mc.getConnection()!=null&&mc.screen==null&&mc.player.isAlive()&&!mc.player.isSpectator())FallingBlossomNetwork.toggle();
        down=now;
    }
}
