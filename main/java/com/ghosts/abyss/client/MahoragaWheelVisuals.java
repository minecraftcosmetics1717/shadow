package com.ghosts.abyss.client;

import com.ghosts.abyss.tenshadows.MahoragaAdaptation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/** Equipment NBT is synchronized by vanilla equipment packets. */
public final class MahoragaWheelVisuals {
    public static final float TILT_DEGREES = -6F;
    public static final float TURN_TICKS = 13F;
    private MahoragaWheelVisuals() {}
    public static float angle(LivingEntity living, ItemStack stack) {
        var tag = stack.getTag();
        if (tag == null || !tag.contains(MahoragaAdaptation.TURN_TIME)) return 0F;
        int turn = tag.getInt(MahoragaAdaptation.TURN_COUNT) & 7;
        double elapsed = living.level().getGameTime() - tag.getLong(MahoragaAdaptation.TURN_TIME) + Minecraft.getInstance().getFrameTime();
        float t = Mth.clamp((float)(elapsed / TURN_TICKS),0F,1F);
        t = t*t*(3F-2F*t);
        return (turn - 1 + t) * Mth.PI / 4F;
    }
    public static void apply(ModelPart wheel, LivingEntity living, ItemStack stack) {
        float tilt=(float)Math.toRadians(TILT_DEGREES), turn=angle(living,stack);
        // Compose Rx(tilt) * Ry(turn), then convert to ModelPart's Z-Y-X convention.
        // This keeps the tilt facing forward instead of rotating it with the wheel.
        double sx=Math.sin(tilt), cx=Math.cos(tilt), sy=Math.sin(turn), cy=Math.cos(turn);
        wheel.xRot=(float)Math.atan2(sx,cx*cy);
        wheel.yRot=(float)Math.asin(Mth.clamp(cx*sy,-1D,1D));
        wheel.zRot=(float)Math.atan2(sx*sy,cy);
    }
}
