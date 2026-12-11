package com.ghosts.abyss.yuta;

import com.mojang.authlib.GameProfile;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.mcreator.jujutsucraft.entity.DagonEntity;
import net.mcreator.jujutsucraft.entity.ZeninNaoyaCursedSpiritEntity;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Set;

/** Appearance only: no ownership, acquisition or ability data changes. */
public final class CopyAppearance {
    public static final String PROFILE = "abyss_copy_skin_profile";
    public static final String TEXTURE = "abyss_copy_texture";
    public static final String LAYOUT = "abyss_copy_texture_layout";
    private static final Set<String> HUMANOIDS = Set.of(
            "sukuna", "sukuna_fushiguro", "sukuna_perfect", "gojo_satoru",
            "gojo_satoru_school_days", "inumaki_toge", "tsukumo_yuki", "choso", "eso",
            "mei_mei", "ishigori_ryu", "nanami_kento", "hanami", "mahito", "zenin_naoya",
            "uraume", "kurusu_hana", "nobara_kugisaki", "yorozu", "ino_takuma", "reggie_star");
    private CopyAppearance() {}

    public static void capture(LivingEntity victim, CompoundTag tag) {
        if (victim instanceof Player player) {
            GameProfile source = player.getGameProfile();
            GameProfile skin = new GameProfile(source.getId(), source.getName());
            // Keep only the same texture property Minecraft already shares for skins.
            skin.getProperties().putAll("textures", source.getProperties().get("textures"));
            tag.put(PROFILE, NbtUtils.writeGameProfile(new CompoundTag(), skin));
            return;
        }
        ResourceLocation type = ForgeRegistries.ENTITY_TYPES.getKey(victim.getType());
        if (type == null || !"jujutsucraft".equals(type.getNamespace())) return;
        String layout;
        if (HUMANOIDS.contains(type.getPath())) layout = "human";
        else if ("jogo".equals(type.getPath())) layout = "jogo";
        else if (victim instanceof DagonEntity dagon && dagon.getEntityData().get(DagonEntity.DATA_form) == 1) layout = "dagon2";
        else if (victim instanceof ZeninNaoyaCursedSpiritEntity naoya && naoya.getEntityData().get(ZeninNaoyaCursedSpiritEntity.DATA_form) == 3) layout = "human";
        else return; // No appropriate UV mapping for the current form yet.
        try {
            // MCreator's public texture selector is shared by these JC models.
            Object result = victim.getClass().getMethod("getTexture").invoke(victim);
            if (!(result instanceof String name) || !name.matches("[a-z0-9_./-]{1,120}") || name.contains("..")) return;
            ResourceLocation texture = ResourceLocation.tryParse("jujutsucraft:textures/entities/" + name + ".png");
            if (texture == null) return;
            tag.putString(TEXTURE, texture.toString());
            tag.putString(LAYOUT, layout);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // A different JC build or unavailable skin must never prevent a loot drop.
        }
    }
}
