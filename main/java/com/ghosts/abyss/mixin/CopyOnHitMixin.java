package com.ghosts.abyss.mixin;
import net.mcreator.jujutsucraft.procedures.LocateRikaProcedure;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
@Pseudo
@Mixin(targets="net.mcreator.jujutsucraft.procedures.EffectCharactorProcedure",remap=false)
public class CopyOnHitMixin {
    @Redirect(method="execute",at=@At(value="INVOKE",target="Lnet/mcreator/jujutsucraft/procedures/LocateRikaProcedure;execute(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;)Z"),remap=false)
    private static boolean jslop$maybeSuppressCopy(LevelAccessor world,Entity entity) {
        // Player acquisition is now through owner-bound death loot. NPC Copy remains native.
        return !(entity instanceof Player) && !entity.getPersistentData().getBoolean("jslop_disable_copy") && LocateRikaProcedure.execute(world,entity);
    }
}
