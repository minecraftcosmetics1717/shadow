package com.ghosts.abyss.mixin;

import com.ghosts.abyss.ability.AbilityScanHandler;
import com.ghosts.abyss.ability.ScannedAbility;
import com.ghosts.abyss.network.PacketActivateAbilitySlot;
import com.ghosts.abyss.tenshadows.TenShadowsSlotBindings;
import com.ghosts.abyss.tenshadows.WellsSummonTracker;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import net.minecraftforge.network.NetworkEvent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.function.Supplier;

/** Only intercept the five contextual pairs. All other slot packets are unchanged. */
@Mixin(value = PacketActivateAbilitySlot.class, remap = false)
public abstract class TenShadowsSlotMixin {
    @Shadow @Final private int selectValue;
    @Shadow @Final private int targetCT;
    @Shadow @Final private boolean press;

    @Inject(method = "handle", at = @At("HEAD"), cancellable = true, remap = false)
    private void abyss$variantKeybind(Supplier<NetworkEvent.Context> contextSupplier, CallbackInfo ci) {
        if (!TenShadowsSlotBindings.handles(targetCT, selectValue)) return;
        NetworkEvent.Context ctx = contextSupplier.get();
        final int binding = selectValue;
        final boolean down = press;
        ctx.enqueueWork(() -> TenShadowsSlotBindings.activate(ctx.getSender(), binding, down));
        ctx.setPacketHandled(true);
        ci.cancel();
    }

    @Mixin(value = AbilityScanHandler.class, remap = false)
    public static abstract class Scan {
        @Inject(method = "checkAvailability", at = @At("RETURN"), cancellable = true, remap = false)
        private static void abyss$separateVariants(ServerPlayer player, double ct,
                                                   List<ScannedAbility> abilities,
                                                   CallbackInfoReturnable<List<ScannedAbility>> cir) {
            if (ct == TenShadowsSlotBindings.CT) {
                cir.setReturnValue(TenShadowsSlotBindings.catalog(player, cir.getReturnValue()));
            }
        }
    }

    @Mixin(targets = "net.mcreator.jujutsucraft.procedures.ReturnShadowProcedure", remap = false)
    public static abstract class Recall {
        @Inject(method = "execute", at = @At("HEAD"), remap = false)
        private static void abyss$recallWells(LevelAccessor world, double x, double y, double z,
                                              Entity entity, CallbackInfo ci) {
            if (entity instanceof ServerPlayer player) WellsSummonTracker.recall(player);
        }
    }
}
