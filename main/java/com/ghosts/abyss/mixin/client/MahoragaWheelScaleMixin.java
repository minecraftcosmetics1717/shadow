package com.ghosts.abyss.mixin.client;

import com.ghosts.abyss.client.MahoragaWheelVisuals;
import net.mcreator.jujutsucraft.item.MahoragaWheelItem;
import net.mcreator.jujutsucraft.client.model.Modelmahoraga;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.util.Collections;
import java.util.Map;
import java.util.function.Consumer;

@Mixin(value = MahoragaWheelItem.Helmet.class, remap = false)
public abstract class MahoragaWheelScaleMixin {
    @Inject(method = "initializeClient", at = @At("HEAD"), cancellable = true, remap = false)
    private void abyss$customWheelModel(Consumer<IClientItemExtensions> consumer, CallbackInfo ci) {
        consumer.accept(new IClientItemExtensions() {
            // Cache baked parts instead of rebuilding the model every render.
            private HumanoidModel<?> model;
            private ModelPart wheel;
            private Object modelSet;
            @Override
            public HumanoidModel<?> getHumanoidArmorModel(LivingEntity living, ItemStack stack, EquipmentSlot slot, HumanoidModel<?> defaultModel) {
                var currentSet = Minecraft.getInstance().getEntityModels();
                if (model == null || currentSet != modelSet) {
                    modelSet = currentSet;
                    Modelmahoraga<?> mahoraga = new Modelmahoraga<>(currentSet.bakeLayer(Modelmahoraga.LAYER_LOCATION));
                    ModelPart head = mahoraga.head;
                    wheel = head.getChild("wheel");
                    wheel.xScale = 1.75F;
                    wheel.yScale = 2.0F;
                    wheel.zScale = 1.75F;
                    ModelPart empty = new ModelPart(Collections.emptyList(), Collections.emptyMap());
                    model = new HumanoidModel<>(new ModelPart(Collections.emptyList(),Map.of("head",head,"hat",empty,"body",empty,"right_arm",empty,"left_arm",empty,"right_leg",empty,"left_leg",empty)));
                }
                MahoragaWheelVisuals.apply(wheel, living, stack);
                model.crouching = living.isCrouching(); model.riding = defaultModel.riding; model.young = living.isBaby();
                return model;
            }
        });
        ci.cancel();
    }
}
