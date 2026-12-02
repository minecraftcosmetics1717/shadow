package com.ghosts.abyss.client;

import com.ghosts.abyss.vessel.VesselGhostState;

import com.ghosts.abyss.entity.VesselBodyEntity;
import com.ghosts.abyss.vessel.VesselShrineAI;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;

/** Client-only presentation state. Never changes actual game mode or camera. */
public final class VesselRenderContext {
    private static VesselBodyEntity hudBody;
    private static VesselBodyEntity handBody;
    private static SkillSnapshot original;

    private VesselRenderContext() {}

    public static VesselBodyEntity viewedBody() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gameMode == null) return null;
        if (hudBody != null) return hudBody;
        if (handBody != null) return handBody;
        Entity camera = mc.getCameraEntity();
        if (camera instanceof VesselBodyEntity body
                && body.vesselOwner().filter(mc.player.getUUID()::equals).isPresent()
                ) return body;
        return null;
    }

    public static boolean isViewing() {
        return VesselGhostState.hidden(Minecraft.getInstance().player) || viewedBody() != null;
    }
    public static VesselBodyEntity hudBody() { return hudBody; }
    public static VesselBodyEntity handBody() { return handBody; }
    public static boolean rendering() { return hudBody != null || handBody != null; }
    public static boolean isLocal(Entity entity) { return entity == Minecraft.getInstance().player; }

    public static void beginHud() {
        hudBody = viewedBody();
        if (hudBody == null || Minecraft.getInstance().player == null) return;
        var vars = Minecraft.getInstance().player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY).orElse(null);
        if (vars == null) return;
        original = new SkillSnapshot(vars, vars.PlayerCurseTechnique, vars.PlayerCurseTechnique2,
                vars.SecondTechnique, vars.PlayerSelectCurseTechnique, vars.PlayerSelectCurseTechniqueCost,
                vars.PlayerSelectCurseTechniqueCostOrgin, vars.PlayerSelectCurseTechniqueName,
                vars.PhysicalAttack, vars.PassiveTechnique);
        int skill = hudBody.possessionSkill();
        // This substitution is render-only. Never send or persist it.
        vars.PlayerCurseTechnique = 1.0D;
        vars.PlayerCurseTechnique2 = 1.0D;
        vars.SecondTechnique = false;
        vars.PlayerSelectCurseTechnique = (skill == 120 || VesselShrineAI.isShrineSkill(skill)) ? skill - 100 : Math.max(0, skill - 4200);
        vars.PlayerSelectCurseTechniqueCostOrgin = VesselShrineAI.actualBaseCost(hudBody, skill);
        vars.PlayerSelectCurseTechniqueCost = vars.PlayerSelectCurseTechniqueCostOrgin * (skill == 120 ? 1.0D : 0.5D);
        vars.PhysicalAttack = VesselShrineAI.isCombo(skill) || (skill >= 4200 && skill <= 4206);
        vars.PassiveTechnique = false;
        String key = switch (skill) {
            case 105 -> "dismantle";
            case 106 -> "cleave";
            case 107 -> "open";
            case 120 -> "malevolent_shrine";
            case 111 -> "dismantle1";
            case 112 -> "dismantle2";
            case 113 -> "dismantle3";
            case 4201 -> "attack2";
            case 4202 -> "attack3";
            case 4203 -> "attack4";
            case 4204 -> "attack5";
            case 4205 -> "attack7";
            case 4206 -> "attack6";
            default -> "attack1";
        };
        vars.PlayerSelectCurseTechniqueName = Component.translatable("jujutsu.technique." + key).getString();
    }

    public static void endHud() {
        if (original != null) {
            original.restore();
            original = null;
        }
        hudBody = null;
    }
    public static void beginHand() { handBody = viewedBody(); }
    public static void endHand() { handBody = null; }
    public static void reset() { endHud(); handBody = null; }

    private record SkillSnapshot(JujutsucraftModVariables.PlayerVariables vars,
                                 double ct1, double ct2, boolean second, double slot,
                                 double cost, double originalCost, String name,
                                 boolean physical, boolean passive) {
        void restore() {
            vars.PlayerCurseTechnique = ct1;
            vars.PlayerCurseTechnique2 = ct2;
            vars.SecondTechnique = second;
            vars.PlayerSelectCurseTechnique = slot;
            vars.PlayerSelectCurseTechniqueCost = cost;
            vars.PlayerSelectCurseTechniqueCostOrgin = originalCost;
            vars.PlayerSelectCurseTechniqueName = name;
            vars.PhysicalAttack = physical;
            vars.PassiveTechnique = passive;
        }
    }
}
