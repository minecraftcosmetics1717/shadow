package com.ghosts.abyss.mixin;

import com.ghosts.abyss.tenshadows.NueBehavior;
import net.mcreator.jujutsucraft.entity.NueEntity;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.registries.ForgeRegistries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Optional JC-S compatibility: keep its three textures without its global entity scan. */
@Pseudo
@Mixin(targets = "net.mcreator.jujutsucrafts.procedures.SetNueTextureProcedure", remap = false)
public abstract class NueTextureOptimizationMixin {
    @Inject(method = "execute(Lnet/minecraftforge/eventbus/api/Event;Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",
            at = @At("HEAD"), cancellable = true, remap = false)
    private static void abyss$setNueTexture(Event event, LevelAccessor world, double x, double y, double z,
                                           Entity entity, CallbackInfo ci) {
        // Both JC-S entry points delegate here. Non-Nue entities never need a scan.
        ci.cancel();
        if (!(entity instanceof NueEntity nue) || !(world instanceof ServerLevel level)) return;
        // TEXTURE is synced entity data; clients receive the server's choice.
        if (nue.getPersistentData().getBoolean("Giant")) {
            nue.setTexture("giantnue");
            return;
        }
        Entity owner = NueBehavior.resolveOwner(level, nue);
        if (owner == null && "nue2".equals(nue.getTexture())) return;
        ResourceLocation type = owner == null ? null : ForgeRegistries.ENTITY_TYPES.getKey(owner.getType());
        boolean vessel = new ResourceLocation("jujutsucraft", "rozetsu_shikigami_vessel_2").equals(type);
        nue.setTexture(vessel ? "nue2" : "nue1");
    }
}
