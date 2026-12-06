package com.ghosts.abyss.mixin;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Remove only JC-S's four repeated Tiger Funeral scale commands. */
@Pseudo
@Mixin(targets = "net.mcreator.jujutsucrafts.procedures.EntitySpawnProcedure", remap = false)
public abstract class TigerFuneralScalingMixin {
    @Redirect(method = "execute(Lnet/minecraftforge/eventbus/api/Event;Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/Entity;)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/commands/Commands;performPrefixedCommand(Lnet/minecraft/commands/CommandSourceStack;Ljava/lang/String;)I",
                    remap = true), remap = false, require = 4)
    private static int abyss$skipTigerScaling(Commands commands, CommandSourceStack source, String command) {
        // The same procedure also has blood projectile and Purple hooks; pass those through.
        if (command.equals("scale set pehkui:model_height 2 @e[type=jujutsucraft:tiger_funeral]")
                || command.equals("scale set pehkui:model_width 2 @e[type=jujutsucraft:tiger_funeral]")
                || command.equals("scale set pehkui:hitbox_height 2 @e[type=jujutsucraft:tiger_funeral]")
                || command.equals("scale set pehkui:hitbox_width 2 @e[type=jujutsucraft:tiger_funeral]")) {
            return 0;
        }
        return commands.performPrefixedCommand(source, command);
    }
}
