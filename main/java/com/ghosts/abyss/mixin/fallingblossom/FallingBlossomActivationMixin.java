package com.ghosts.abyss.mixin.fallingblossom;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Only mask the shared key's crouch query; the actual crouch state is untouched. */
@Mixin(targets="net.mcreator.jujutsucraft.procedures.KeySimpleDomainOnKeyPressedProcedure",remap=false)
public abstract class FallingBlossomActivationMixin {
    @Redirect(method="execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/Entity;m_6144_()Z",remap=false),require=0,remap=false)
    private static boolean abyss$noSharedFbeSrg(Entity e){return !(e instanceof Player)&&e.isShiftKeyDown();}
    @Redirect(method="execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/Entity;isShiftKeyDown()Z",remap=false),require=0,remap=false)
    private static boolean abyss$noSharedFbeMapped(Entity e){return !(e instanceof Player)&&e.isShiftKeyDown();}
}
