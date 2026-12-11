package com.ghosts.abyss.mixin;

import com.ghosts.abyss.angel.JacobsTrumpet;
import com.ghosts.abyss.yuta.ClientYutaTechniqueCache;
import com.ghosts.abyss.yuta.YutaTechniqueRegistry;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.mcreator.jujutsucraft.procedures.TechniqueDecideProcedure;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets="net.mcreator.jujutsucraft.procedures.KeyChangeTechniqueOnKeyPressedProcedure", remap=false)
public class YutaTechniqueDisplayMixin {
    @Inject(method="execute", at=@At("HEAD"), cancellable=true, remap=false)
    private static void jslop$yutaRegisteredDisplay(LevelAccessor world,double x,double y,double z,Entity entity,CallbackInfo ci) {
        if (!(entity instanceof Player p)) return;
        var v = p.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (v == null || (v.SecondTechnique ? v.PlayerCurseTechnique2 : v.PlayerCurseTechnique) != 5D) return;
        if (com.ghosts.abyss.ability.AbilityScanHandler.isPermissive()) return;
        boolean client = world.isClientSide();
        var list = p.getPersistentData().getList(YutaTechniqueRegistry.KEY_LIST, 10);
        var cache = ClientYutaTechniqueCache.getAll();
        int count = client ? cache.size() : list.size();
        boolean allowed = client || p instanceof ServerPlayer server && (JacobsTrumpet.rikaPresent(server)
                || (p.hasEffect(JujutsucraftModMobEffects.DOMAIN_EXPANSION.get()) && !p.getPersistentData().getBoolean("Failed")));
        int slot = (int)v.PlayerSelectCurseTechnique;
        boolean backward = p.isShiftKeyDown();
        int step = backward ? -1 : 1;
        int start;
        if (slot >= 100) {
            int index = slot - 100;
            if (v.noChangeTechnique) {
                if (allowed && index < count && (client ? cache.get(index).enabled() : YutaTechniqueRegistry.enabled(list.getCompound(index)))) {
                    commit(p, client, cache, list, index); ci.cancel(); return;
                }
                // Exact reselection cannot silently substitute a different copied skill.
                TechniqueDecideProcedure.execute(p,false,true,0D,5D,2D,Component.translatable("jujutsu.technique.attack3").getString());
                ci.cancel(); return;
            }
            start = index + step;
        } else if (!v.noChangeTechnique && slot == 2 && !backward) start = 0;
        else if (!v.noChangeTechnique && slot == 3 && backward) start = count - 1;
        else return;
        if (allowed) for (int i=start; i>=0 && i<count; i+=step) {
            if (client ? cache.get(i).enabled() : YutaTechniqueRegistry.enabled(list.getCompound(i))) {
                commit(p,client,cache,list,i); ci.cancel(); return;
            }
        }
        // Continue into JC's normal wheel at the same boundary as the original Copy hook.
        if (slot >= 100) v.PlayerSelectCurseTechnique = backward ? 3D : 2D;
    }
    private static void commit(Player p,boolean client,java.util.List<ClientYutaTechniqueCache.Entry> cache,net.minecraft.nbt.ListTag list,int index) {
        String name = client ? cache.get(index).name() : list.getCompound(index).getString("name");
        double ce = client ? cache.get(index).ceCost() : list.getCompound(index).getDouble("ce_cost");
        TechniqueDecideProcedure.execute(p,false,false,ce,5D,100D+index,name);
    }
}
