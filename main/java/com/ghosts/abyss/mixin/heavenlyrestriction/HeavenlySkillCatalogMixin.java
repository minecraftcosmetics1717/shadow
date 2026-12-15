package com.ghosts.abyss.mixin.heavenlyrestriction;
import com.ghosts.abyss.ability.AbilityScanHandler;
import com.ghosts.abyss.heavenlyrestriction.HeavenlySkillSet;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = AbilityScanHandler.class, remap = false)
public abstract class HeavenlySkillCatalogMixin {
    @Inject(method = "scanAndSync", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$catalog(ServerPlayer p, CallbackInfo ci) {
        if (!HeavenlySkillSet.active(p)) return;
        HeavenlySkillSet.syncCatalog(p);
        ci.cancel();
    }
}
