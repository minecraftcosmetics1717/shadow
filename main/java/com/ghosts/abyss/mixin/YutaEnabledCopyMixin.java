package com.ghosts.abyss.mixin;

import com.ghosts.abyss.yuta.YutaTechniqueRegistry;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Guard native paths even if an old copied item or sword is present. */
@Mixin(targets="net.mcreator.jujutsucraft.procedures.AuthenticMutualLoveActiveProcedure", priority=25000, remap=false)
public abstract class YutaEnabledCopyMixin {
    @Inject(method="execute",at=@At("HEAD"),cancellable=true,remap=false)
    private static void abyss$noFallback(LevelAccessor world,double x,double y,double z,Entity entity,CallbackInfo ci) {
        if (entity instanceof ServerPlayer p && YutaTechniqueRegistry.hasYutaCT(p) && YutaTechniqueRegistry.getDomainIdx(p)<0) ci.cancel();
    }
    @Mixin(targets="net.mcreator.jujutsucraft.procedures.CopiedCursedTechniqueRightclickedProcedure",priority=25000,remap=false)
    public static abstract class ItemUse {
        @Inject(method="execute",at=@At("HEAD"),cancellable=true,remap=false)
        private static void abyss$guardItem(LevelAccessor world,double x,double y,double z,Entity entity,ItemStack stack,CallbackInfo ci) {
            if (!(entity instanceof ServerPlayer p) || !YutaTechniqueRegistry.hasYutaCT(p) || !stack.hasTag()) return;
            int skill = (int)stack.getTag().getDouble("skill");
            if (skill>0 && (!YutaTechniqueRegistry.isSkillEnabled(p,skill)
                    || (stack.getTag().hasUUID("abyss_copy_sword_owner") && !p.getUUID().equals(stack.getTag().getUUID("abyss_copy_sword_owner"))))) ci.cancel();
        }
    }
}
