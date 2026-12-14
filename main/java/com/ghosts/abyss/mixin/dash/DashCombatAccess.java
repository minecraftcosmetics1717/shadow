package com.ghosts.abyss.mixin.dash;

import com.ghosts.abyss.combat.CombatManager;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Use CombatManager's existing cleanup rather than inventing another block state. */
@Mixin(value=CombatManager.class,remap=false)
public interface DashCombatAccess {
    @Accessor(value="STAGGER_UNTIL",remap=false)
    static Map<UUID,Integer> abyss$staggerDeadlines(){throw new AssertionError();}
    @Invoker(value="remove",remap=false)
    static void abyss$clearCombat(ServerPlayer p){throw new AssertionError();}
}
