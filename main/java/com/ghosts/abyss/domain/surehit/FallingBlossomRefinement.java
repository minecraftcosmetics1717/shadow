package com.ghosts.abyss.domain.surehit;

import com.ghosts.abyss.AbyssGamerules;
import com.ghosts.abyss.domain.clash.RefinementPoints;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Uses the same domain-refinement point pool as Simple Domain. */
@Mod.EventBusSubscriber(modid="abyss", bus=Mod.EventBusSubscriber.Bus.FORGE)
public final class FallingBlossomRefinement {
    public static final int MAX=20;
    private static final String KEY="abyss_falling_blossom_refinement";
    private FallingBlossomRefinement(){}
    public static int level(ServerPlayer p){return Math.max(0,Math.min(MAX,p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getInt(KEY)));}
    private static void set(ServerPlayer p,int value){var root=p.getPersistentData();var saved=root.getCompound(Player.PERSISTED_NBT_TAG);saved.putInt(KEY,Math.max(0,Math.min(MAX,value)));root.put(Player.PERSISTED_NBT_TAG,saved);}
    public static void purchase(ServerPlayer p){
        if(!AbyssGamerules.isEnabled(p,AbyssGamerules.DOMAIN_REFINEMENT))return;
        int current=level(p), points=RefinementPoints.getAvailable(p);
        if(current>=MAX||points<1)return;
        set(p,current+1);p.getPersistentData().putDouble(RefinementPoints.KEY_AVAILABLE,points-1D);
    }
    @SubscribeEvent public static void clone(PlayerEvent.Clone e){if(e.getEntity() instanceof ServerPlayer p&&e.getOriginal() instanceof ServerPlayer old)set(p,level(old));}
}
