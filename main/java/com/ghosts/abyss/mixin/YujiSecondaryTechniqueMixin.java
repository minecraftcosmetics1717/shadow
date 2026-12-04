package com.ghosts.abyss.mixin;

import com.ghosts.abyss.vessel.VesselAwakening;
import com.ghosts.abyss.vessel.YujiProgression;
import net.mcreator.jujutsucraft.init.JujutsucraftModItems;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelAccessor;
import net.minecraftforge.registries.ForgeRegistries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.mcreator.jujutsucraft.procedures.PlayerTickSecondTechniqueProcedure", priority = 20000, remap = false)
public abstract class YujiSecondaryTechniqueMixin {
    private static boolean abyss$temporaryTool(ItemStack stack) {
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return stack.is(JujutsucraftModItems.LOUDSPEAKER.get()) ||
                new ResourceLocation("jujutsucrafts", "cursed_sword_bracelet").equals(id);
    }
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$noBloodSecondary(LevelAccessor world, double x, double y, double z, Entity entity, CallbackInfo ci) {
        if (!(entity instanceof ServerPlayer player) || !VesselAwakening.isItadori(player)) return;
        YujiProgression.clearBloodSecondary(player);
        if (YujiProgression.paintings(player) < 9 || abyss$temporaryTool(player.getMainHandItem())
                || abyss$temporaryTool(player.getOffhandItem())) return;
        var vars = player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (vars == null) return;
        // Native branch would assign 10 at nine paintings. Preserve the normal main CT instead.
        if (vars.PlayerCurseTechnique2 != 21D || vars.SecondTechnique) {
            vars.PlayerCurseTechnique2 = 21D;
            vars.SecondTechnique = false;
            vars.PlayerSelectCurseTechnique = 0D;
            vars.noChangeTechnique = true;
            YujiProgression.describe(player, 0);
            vars.syncPlayerVariables(player);
        }
        ci.cancel();
    }
}
