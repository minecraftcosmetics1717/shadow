package com.ghosts.abyss.domain.surehit;

import com.ghosts.abyss.AbyssGamerules;
import com.ghosts.abyss.domain.clash.RefinementPoints;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid="abyss", bus=Mod.EventBusSubscriber.Bus.FORGE)
public final class SimpleDomainRefinement {
    public static final int MAX = 20;
    private static final String KEY = "abyss_simple_domain_refinement";
    private SimpleDomainRefinement() {}
    public static int level(ServerPlayer p) {
        return Math.max(0, Math.min(MAX, p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getInt(KEY)));
    }
    private static void set(ServerPlayer p, int n) {
        CompoundTag root=p.getPersistentData(), saved=root.getCompound(Player.PERSISTED_NBT_TAG);
        saved.putInt(KEY, Math.max(0,Math.min(MAX,n))); root.put(Player.PERSISTED_NBT_TAG,saved);
    }
    public static double capacity(ServerPlayer p) { return 100D+5D*level(p); }
    public static void purchase(ServerPlayer p) {
        if (!AbyssGamerules.isEnabled(p,AbyssGamerules.DOMAIN_REFINEMENT)) return;
        int points=RefinementPoints.getAvailable(p), n=level(p);
        if (n>=MAX || points<1) return;
        set(p,n+1);
        p.getPersistentData().putDouble(RefinementPoints.KEY_AVAILABLE, points-1D);
    }
    @SubscribeEvent public static void clone(PlayerEvent.Clone e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            set(p,e.getOriginal().getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getInt(KEY));
        }
    }
    // Operator-only test points; actual awards still come from the existing refinement system.
    @SubscribeEvent public static void commands(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("abysssimpledomain").requires(s->s.hasPermission(2))
                .then(Commands.literal("points").then(Commands.argument("amount",IntegerArgumentType.integer(1,10000))
                        .executes(c->{ServerPlayer p=c.getSource().getPlayerOrException();
                            RefinementPoints.grantRefinementPoints(p,IntegerArgumentType.getInteger(c,"amount"));
                            SimpleDomainNetwork.syncRefinement(p); return 1;}))));
    }
}
