package com.ghosts.abyss.mixin.simpledomain;
import com.ghosts.abyss.domain.surehit.SimpleDomainMastery;
import com.ghosts.abyss.phone.PhoneUnlocks;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
public final class AntiDomainRefinementUnlockMixin {
    @Mixin(targets="com.ghosts.abyss.domain.surehit.SimpleDomainRefinement",remap=false)
    public static class Simple {
        @Inject(method="purchase",at=@At("HEAD"),cancellable=true,remap=false)
        private static void abyss$gate(ServerPlayer p,CallbackInfo ci){if(!SimpleDomainMastery.learned(p))ci.cancel();}
    }
    @Mixin(targets="com.ghosts.abyss.domain.surehit.FallingBlossomRefinement",remap=false)
    public static class Blossom {
        @Inject(method="purchase",at=@At("HEAD"),cancellable=true,remap=false)
        private static void abyss$gate(ServerPlayer p,CallbackInfo ci){if(!PhoneUnlocks.fallingBlossom(p))ci.cancel();}
    }
}
