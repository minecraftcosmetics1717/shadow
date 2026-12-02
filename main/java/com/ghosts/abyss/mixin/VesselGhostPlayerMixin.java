package com.ghosts.abyss.mixin;

import com.ghosts.abyss.vessel.VesselGhostState;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Synced independently of the player-list game mode, including on remote clients. */
@Mixin(Player.class)
public abstract class VesselGhostPlayerMixin implements VesselGhostState {
    @Unique private static final EntityDataAccessor<Boolean> abyss$POSSESSED =
            SynchedEntityData.defineId(Player.class, EntityDataSerializers.BOOLEAN);

    @Inject(method = "defineSynchedData", at = @At("TAIL"))
    private void abyss$definePossessionFlag(CallbackInfo ci) {
        ((Player)(Object)this).getEntityData().define(abyss$POSSESSED, false);
    }

    @Override public boolean abyss$isPossessed() {
        return ((Player)(Object)this).getEntityData().get(abyss$POSSESSED);
    }

    @Override public void abyss$setPossessed(boolean possessed) {
        ((Player)(Object)this).getEntityData().set(abyss$POSSESSED, possessed);
    }
}
