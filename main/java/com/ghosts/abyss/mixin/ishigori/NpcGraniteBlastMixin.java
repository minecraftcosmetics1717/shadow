package com.ghosts.abyss.mixin.ishigori;

import com.ghosts.abyss.ishigori.NpcGraniteBlast;
import net.mcreator.jujutsucraft.entity.IshigoriRyuEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Route only Ryu NPC's beam skills. Native physical attacks, domains and player casts are untouched. */
@Mixin(targets = "net.mcreator.jujutsucraft.procedures.CursedTechniqueIshigoriProcedure", remap = false, priority = 30000)
public abstract class NpcGraniteBlastMixin {
    @Inject(method = "execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$npcBeam(LevelAccessor world, double x, double y, double z, Entity entity, CallbackInfo ci) {
        if (!(entity instanceof IshigoriRyuEntity npc)) return;
        int skill = (int)npc.getPersistentData().getDouble("skill");
        if (!NpcGraniteBlast.supports(skill)) return;
        ci.cancel();
        NpcGraniteBlast.tick(npc);
    }
}
