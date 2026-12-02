package com.ghosts.abyss.compat;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;
import java.util.logging.Logger;

/** Disable only JJSK's merged player wheel callback, after all injectors have run.
 * Do not load Minecraft classes or JJSK classes during Mixin configuration. */
public final class AbyssMixinPlugin implements IMixinConfigPlugin {
    private static final Logger LOG = Logger.getLogger("AbyssMixinPlugin");
    private static final String TARGET = "net.mcreator.jujutsucraft.procedures.KeyChangeTechniqueOnKeyPressedProcedure";
    private static final String TRIGGER = "com.ghosts.abyss.mixin.YujiSkillSelectionMixin";
    private static final String OWNER = "net.mcreator.jujutsucrafts.mixins.KeyChangeTechniqueOnKeyPressedProcedureMixin";
    private static final String MERGED = "Lorg/spongepowered/asm/mixin/transformer/meta/MixinMerged;";
    private static final String PLAYER = "net/minecraft/world/entity/player/Player";
    private static final String ENTITY = "Lnet/minecraft/world/entity/Entity;";
    private static final String CALLBACK = "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;";
    private static final String HANDLER_DESC = "(Lnet/minecraft/world/level/LevelAccessor;DDD" + ENTITY + CALLBACK + ")V";

    @Override public void onLoad(String mixinPackage) {}
    @Override public String getRefMapperConfig() { return null; }
    @Override public boolean shouldApplyMixin(String targetClassName, String mixinClassName) { return true; }
    @Override public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}
    @Override public List<String> getMixins() { return null; }
    @Override public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo info) {}

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo info) {
        if (!TARGET.equals(targetClassName) || !TRIGGER.equals(mixinClassName)) return;
        int count = bypassPlayerSelector(targetClass);
        if (count == 1) {
            LOG.info("[Abyss] JujutsuCraftS player selector bypass enabled; JC and Abyss own player selection.");
        } else {
            LOG.warning("[Abyss] JujutsuCraftS selector callback not uniquely identified; bypass NOT enabled (addon absent or version differs).");
        }
    }

    /** Identify by Mixin's origin metadata, not its generated handler name or injection priority. */
    static int bypassPlayerSelector(ClassNode target) {
        MethodNode found = null;
        for (MethodNode m : target.methods) {
            if (!HANDLER_DESC.equals(m.desc) || (m.access & Opcodes.ACC_STATIC) == 0) continue;
            if (!fromAddon(m.visibleAnnotations) && !fromAddon(m.invisibleAnnotations)) continue;
            if (found != null) return 0; // Fail closed on unexpected addon layouts.
            found = m;
        }
        if (found == null) return 0;
        if (alreadyGuarded(found)) return 1;

        // Locals: world=0, x=1/2, y=3/4, z=5/6, entity=7, CallbackInfo=8.
        // Calculate rather than relying on a hard-coded index. Do not cancel CallbackInfo:
        // returning from the addon callback lets all other injectors and JC's method run.
        int entityLocal = 0;
        for (Type arg : Type.getArgumentTypes(found.desc)) {
            if (ENTITY.equals(arg.getDescriptor())) break;
            entityLocal += arg.getSize();
        }
        LabelNode original = new LabelNode();
        InsnList guard = new InsnList();
        guard.add(new VarInsnNode(Opcodes.ALOAD, entityLocal));
        guard.add(new TypeInsnNode(Opcodes.INSTANCEOF, PLAYER));
        guard.add(new JumpInsnNode(Opcodes.IFEQ, original));
        guard.add(new InsnNode(Opcodes.RETURN));
        guard.add(original);
        found.instructions.insert(guard);
        found.maxStack = Math.max(found.maxStack, 1);
        return 1;
    }

    private static boolean fromAddon(List<AnnotationNode> annotations) {
        if (annotations == null) return false;
        for (AnnotationNode a : annotations) {
            if (!MERGED.equals(a.desc) || a.values == null) continue;
            for (int i = 0; i + 1 < a.values.size(); i += 2) {
                if ("mixin".equals(a.values.get(i)) && OWNER.equals(a.values.get(i + 1))) return true;
            }
        }
        return false;
    }

    private static boolean alreadyGuarded(MethodNode method) {
        AbstractInsnNode first = method.instructions.getFirst();
        while (first != null && first.getOpcode() < 0) first = first.getNext();
        if (!(first instanceof VarInsnNode v) || v.getOpcode() != Opcodes.ALOAD || v.var != 7) return false;
        AbstractInsnNode next = first.getNext();
        if (!(next instanceof TypeInsnNode type) || type.getOpcode() != Opcodes.INSTANCEOF || !PLAYER.equals(type.desc)) return false;
        AbstractInsnNode jump = next.getNext();
        return jump != null && jump.getOpcode() == Opcodes.IFEQ && jump.getNext() != null
                && jump.getNext().getOpcode() == Opcodes.RETURN;
    }
}
