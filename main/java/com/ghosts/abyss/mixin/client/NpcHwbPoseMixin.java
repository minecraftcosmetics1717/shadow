package com.ghosts.abyss.mixin.client;

import com.ghosts.abyss.client.domain.HwbVisuals;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;

/** JC's native simple_domain2 animation is a one-second clip. Hold its final pose only
 * while the synchronized NPC basket is active, not on the player model. */
@Pseudo
@Mixin(targets={
        "net.mcreator.jujutsucraft.entity.SukunaEntity",
        "net.mcreator.jujutsucraft.entity.SukunaFushiguroEntity",
        "net.mcreator.jujutsucraft.entity.SukunaPerfectEntity",
        "net.mcreator.jujutsucraft.entity.KashimoHajimeEntity",
        "net.mcreator.jujutsucraft.entity.ReggieStarEntity",
        "net.mcreator.jujutsucraft.entity.KenjakuEntity",
        "net.mcreator.jujutsucraft.entity.CursedSpiritGrade015Entity",
        "net.mcreator.jujutsucrafts.entity.YorozuTsumakiEntity",
        "net.mcreator.jujutsucrafts.entity.KamoNoritoshiEntity",
        "net.mcreator.jujutsucrafts.entity.UraumeHeianEntity",
        "net.mcreator.jujutsucrafts.entity.KaoriKenjakuEntity",
        "net.mcreator.jujutsucrafts.entity.KashimoOldEntity",
        "net.mcreator.jujutsucrafts.entity.CursedSpiritSugawaraMichizaneEntity",
        "net.mcreator.jujutsucrafts.entity.TairaNoMasakadoEntity"
},remap=false)
public abstract class NpcHwbPoseMixin {
    @Unique private static final RawAnimation ABYSS_HWB_POSE=RawAnimation.begin().thenPlayAndHold("simple_domain2");
    @Inject(method="procedurePredicate",at=@At("HEAD"),cancellable=true,remap=false,require=0)
    private void abyss$holdSign(AnimationState<?> state,CallbackInfoReturnable<PlayState> cir){
        if((Object)this instanceof LivingEntity mob && HwbVisuals.active(mob))
            cir.setReturnValue(state.setAndContinue(ABYSS_HWB_POSE));
    }
}
