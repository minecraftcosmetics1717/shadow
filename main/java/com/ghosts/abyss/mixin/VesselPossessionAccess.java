package com.ghosts.abyss.mixin;

import com.ghosts.abyss.vessel.VesselPossession;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.Map;
import java.util.UUID;

/** Reuse the existing possession start and recovery path rather than creating a second body. */
@Mixin(value = VesselPossession.class, remap = false)
public interface VesselPossessionAccess {
    @Invoker("start")
    static void abyss$start(ServerPlayer player) { throw new AssertionError(); }

    @Accessor("ACTIVE")
    static Map<UUID, ?> abyss$sessions() { throw new AssertionError(); }
}
