package com.ghosts.abyss.mixin;

import com.ghosts.abyss.angel.JacobsTrumpet;
import com.ghosts.abyss.ability.ExactAbilitySlots;
import com.ghosts.abyss.yuta.ClientYutaTechniqueCache;
import net.minecraft.world.entity.player.Player;
import com.ghosts.abyss.yuta.YutaTechniqueRegistry;
import net.mcreator.jujutsucraft.init.JujutsucraftModItems;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Before the old registered-skill key hook charges CE and starts the copied attack. */
@Pseudo
@Mixin(targets="net.mcreator.jujutsucraft.procedures.KeyStartTechniqueOnKeyPressedProcedure",priority=2000,remap=false)
public abstract class YutaCopiedLadderMixin {
    @Inject(method="execute",at=@At("HEAD"),cancellable=true,remap=false)
    private static void abyss$copiedLadder(LevelAccessor world,double x,double y,double z,Entity entity,CallbackInfo ci) {
        if (!(entity instanceof Player player)) return;
        var v=player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (v==null || (v.SecondTechnique?v.PlayerCurseTechnique2:v.PlayerCurseTechnique)!=5D) return;
        int index=(int)v.PlayerSelectCurseTechnique-100;
        if (world.isClientSide()) {
            var entries = ClientYutaTechniqueCache.getAll();
            if (index >= 0 && index < entries.size() && entries.get(index).skill() == JacobsTrumpet.SKILL) ci.cancel();
            return;
        }
        if (!(player instanceof ServerPlayer p)) return;
        var entries=YutaTechniqueRegistry.getList(p);
        if(index<0 || index>=entries.size() || entries.getCompound(index).getDouble("skill")!=JacobsTrumpet.SKILL) return;
        if (YutaTechniqueRegistry.isEnabled(p,index)) JacobsTrumpet.summonCopied(p);
        ci.cancel();
    }
    // Dedicated ability keybinds bypass the native key procedure entirely.
    @Mixin(value=ExactAbilitySlots.class, remap=false)
    public static abstract class ExactSlots {
        @Inject(method="startCopied", at=@At("HEAD"), cancellable=true, remap=false)
        private static void abyss$exactLadder(ServerPlayer p, JujutsucraftModVariables.PlayerVariables vars,
                                             int index, CallbackInfoReturnable<Boolean> cir) {
            var entries=YutaTechniqueRegistry.getList(p);
            if (index < 0 || index >= entries.size() || entries.getCompound(index).getDouble("skill") != JacobsTrumpet.SKILL) return;
            cir.setReturnValue(YutaTechniqueRegistry.isEnabled(p,index) && JacobsTrumpet.summonCopied(p));
        }
    }
    @Pseudo
    @Mixin(targets="net.mcreator.jujutsucraft.procedures.CopiedCursedTechniqueRightclickedProcedure",priority=2000,remap=false)
    public static abstract class CopiedItem {
        @Inject(method="execute",at=@At("HEAD"),cancellable=true,remap=false)
        private static void abyss$replaceCopiedLadder(LevelAccessor world,double x,double y,double z,Entity entity,ItemStack stack,CallbackInfo ci) {
            if (!(entity instanceof ServerPlayer p)) return;
            if (stack.is(JujutsucraftModItems.COPIED_CURSED_TECHNIQUE.get())) {
                p.displayClientMessage(Component.literal("Copy abilities are now acquired through Rika."),true);
                ci.cancel(); return;
            }
            if (!stack.is(JujutsucraftModItems.SWORD_OKKOTSU_YUTA.get()) || !stack.hasTag() || stack.getTag().getDouble("skill")!=JacobsTrumpet.SKILL) return;
            // ItemStack.use owns the held sword channel; never execute the old one-shot cast.
            ci.cancel();
        }
    }
    /** Intercept the stack before JC's sword right-click procedure is called.
     * Use the same item-use protocol as a bow or trumpet on both logical sides. */
    @Mixin(ItemStack.class)
    public static abstract class SwordUse {
        @Inject(method="getUseDuration", at=@At("HEAD"), cancellable=true)
        private void abyss$ladderUseDuration(CallbackInfoReturnable<Integer> cir) {
            if (JacobsTrumpet.isLadderSword((ItemStack)(Object)this)) cir.setReturnValue(72000);
        }
        @Inject(method="use", at=@At("HEAD"), cancellable=true)
        private void abyss$holdLadderSword(Level level, Player player, InteractionHand hand,
                                           CallbackInfoReturnable<InteractionResultHolder<ItemStack>> cir) {
            ItemStack stack = (ItemStack)(Object)this;
            if (!JacobsTrumpet.isLadderSword(stack)) return;
            if (level.isClientSide) {
                player.startUsingItem(hand);
                cir.setReturnValue(InteractionResultHolder.consume(stack));
            } else if (player instanceof ServerPlayer p && JacobsTrumpet.beginDomainSword(p, stack, hand)) {
                cir.setReturnValue(InteractionResultHolder.consume(stack));
            } else {
                cir.setReturnValue(InteractionResultHolder.fail(stack));
            }
        }
    }
    /** A third-party key hook must never leave a registered copied Ladder on JC's old path. */
    @Pseudo
    @Mixin(targets="net.mcreator.jujutsucraft.procedures.TechniqueJacobsLadderProcedure", remap=false)
    public static abstract class NativeExecution {
        @Inject(method="execute", at=@At("HEAD"), cancellable=true, remap=false)
        private static void abyss$guardNativeLadder(LevelAccessor world, Entity entity, CallbackInfo ci) {
            if (!(entity instanceof ServerPlayer p)) return;
            var v = p.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
            if (v == null || (v.SecondTechnique ? v.PlayerCurseTechnique2 : v.PlayerCurseTechnique) != 5D
                    || p.getPersistentData().getDouble("skill") != JacobsTrumpet.SKILL
                    || !com.ghosts.abyss.yuta.CopySkillCatalog.knows(p, JacobsTrumpet.SKILL)) return;
            JacobsTrumpet.rejectNativeCopied(p);
            ci.cancel();
        }
    }
}
