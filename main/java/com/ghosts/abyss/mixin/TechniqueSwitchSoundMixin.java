
package com.ghosts.abyss.mixin;

import net.minecraft.commands.Commands;
import net.minecraft.commands.CommandSourceStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Commands.class)
public abstract class TechniqueSwitchSoundMixin {

    @Inject(
            method = "performPrefixedCommand",
            at = @At("HEAD"),
            cancellable = true
    )
    private void abyss$muteTechniqueSwitch(
            CommandSourceStack source,
            String command,
            CallbackInfoReturnable<Integer> cir
    ) {
        if (!"playsound ui.button.click master @s".equals(command)) {
            return;
        }

        boolean techniqueSwitch = StackWalker.getInstance().walk(
                frames -> frames.anyMatch(frame -> {
                    String name = frame.getClassName();

                    return name.equals(
                            "net.mcreator.jujutsucraft.procedures.PlayerTickEvent2Procedure"
                    ) || name.equals(
                            "net.mcreator.jujutsucrafts.procedures.SneakProcedure"
                    );
                })
        );

        if (techniqueSwitch) {
            cir.setReturnValue(0);
        }
    }
}
