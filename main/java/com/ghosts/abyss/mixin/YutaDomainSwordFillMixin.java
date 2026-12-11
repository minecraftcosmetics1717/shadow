package com.ghosts.abyss.mixin;

import com.ghosts.abyss.yuta.YutaTechniqueRegistry;
import net.mcreator.jujutsucraft.entity.EntityItemEntity;
import net.mcreator.jujutsucraft.init.JujutsucraftModItems;
import net.mcreator.jujutsucraft.init.JujutsucraftModMobEffects;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelAccessor;
import net.minecraftforge.items.ItemHandlerHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.util.ArrayList;
import java.util.List;

@Mixin(targets="net.mcreator.jujutsucraft.procedures.EntityItemRightClickedOnEntityProcedure", remap=false)
public class YutaDomainSwordFillMixin {
    @Inject(method="execute",at=@At("HEAD"),cancellable=true,remap=false)
    private static void jslop$yutaSwordFill(LevelAccessor world, Entity entity, Entity sourceentity, CallbackInfo ci) {
        if (!(world instanceof ServerLevel level) || !(sourceentity instanceof ServerPlayer p)
                || !YutaTechniqueRegistry.hasYutaCT(p) || !(entity instanceof EntityItemEntity swordEntity)) return;
        if (!isDecoration(swordEntity)) return;
        ItemStack sword = swordEntity.getItemBySlot(EquipmentSlot.HEAD).copy();
        if (!sword.is(JujutsucraftModItems.SWORD_OKKOTSU_YUTA.get())) return;
        // Never let native fallback roll from old copied items when the enabled pool is empty.
        ci.cancel();
        if (!p.hasEffect(JujutsucraftModMobEffects.DOMAIN_EXPANSION.get()) || p.getPersistentData().getDouble("skill_domain") != 5D
                || p.getPersistentData().getBoolean("Failed")) return;
        String owner = swordEntity.getPersistentData().getString("OWNER_UUID");
        if (!owner.isEmpty() && !owner.equals(p.getStringUUID())) return;
        var list = YutaTechniqueRegistry.getList(p);
        List<CompoundTag> pool = new ArrayList<>();
        for (int i=0;i<list.size();i++) if (YutaTechniqueRegistry.enabled(list.getCompound(i))) pool.add(list.getCompound(i));
        if (pool.isEmpty()) { p.displayClientMessage(Component.literal("No copied abilities are enabled."),true); return; }
        CompoundTag tech = pool.get(level.random.nextInt(pool.size()));
        var tag = sword.getOrCreateTag();
        tag.putDouble("skill",tech.getDouble("skill")); tag.putDouble("COOLDOWN_TICKS",tech.getDouble("cooldown_ticks"));
        tag.putString("SHIKIGAMI_NAME",tech.getString("shikigami_name")); tag.putDouble("SHIKIGAMI_HP",tech.getDouble("shikigami_hp"));
        tag.putUUID("abyss_copy_sword_owner",p.getUUID());
        sword.setHoverName(Component.literal(tech.getString("name"))); sword.setCount(1);
        p.getCooldowns().addCooldown(sword.getItem(),10);
        if (p.getMainHandItem().isEmpty()) p.setItemInHand(InteractionHand.MAIN_HAND,sword);
        else ItemHandlerHelper.giveItemToPlayer(p,sword);
        p.getInventory().setChanged(); swordEntity.discard();
    }
    @SuppressWarnings("unchecked")
    private static boolean isDecoration(EntityItemEntity entity) {
        try {
            var field = EntityItemEntity.class.getDeclaredField("DATA_domain_decoration");
            field.setAccessible(true);
            var accessor = (net.minecraft.network.syncher.EntityDataAccessor<Boolean>)field.get(null);
            return entity.getEntityData().get(accessor);
        } catch (ReflectiveOperationException e) { return false; }
    }
}
