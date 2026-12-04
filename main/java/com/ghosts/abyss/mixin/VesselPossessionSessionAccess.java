package com.ghosts.abyss.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Request an ordinary possession timeout on the next owner tick. */
@Mixin(targets = "com.ghosts.abyss.vessel.VesselPossession$Session", remap = false)
public interface VesselPossessionSessionAccess {
    @Accessor("elapsed")
    void abyss$setElapsed(int elapsed);
}
