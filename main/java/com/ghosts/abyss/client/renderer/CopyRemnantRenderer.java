package com.ghosts.abyss.client.renderer;

import com.ghosts.abyss.ModItems;
import com.ghosts.abyss.yuta.CopyAppearance;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.minecraft.MinecraftProfileTexture;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/** Reusable stylized block-model costume tokens. No entity rendering or per-frame model baking. */
public final class CopyRemnantRenderer extends BlockEntityWithoutLevelRenderer {
    private static final ResourceLocation FALLBACK = new ResourceLocation("abyss", "textures/item/copy_remnant_fallback.png");
    private static CopyRemnantRenderer instance;
    private final Map<String, ModelPart> parts = new HashMap<>();
    private record Appearance(ResourceLocation texture, String layout, boolean slim) {}
    private static final class Skin {
        volatile Appearance appearance;
        Skin(Appearance appearance) { this.appearance = appearance; }
    }
    // Cache by the saved profile (including its texture property), rather than just a username.
    private final Map<CompoundTag, Skin> skins = new LinkedHashMap<>(32, .75F, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<CompoundTag, Skin> eldest) { return size() > 256; }
    };
    private CopyRemnantRenderer(Minecraft mc) {
        super(mc.getBlockEntityRenderDispatcher(), mc.getEntityModels());
    }
    public static CopyRemnantRenderer get() {
        if (instance == null) instance = new CopyRemnantRenderer(Minecraft.getInstance());
        return instance;
    }
    private Appearance appearance(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (tag == null) return fallback();
        if (tag.contains(CopyAppearance.PROFILE, Tag.TAG_COMPOUND)) {
            CompoundTag key = tag.getCompound(CopyAppearance.PROFILE);
            Skin cached = skins.get(key);
            if (cached != null) return cached.appearance;
            GameProfile profile;
            try { profile = NbtUtils.readGameProfile(key); }
            catch (RuntimeException ignored) { return fallback(); }
            if (profile == null || profile.getId() == null) return fallback();
            Minecraft mc = Minecraft.getInstance();
            var info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(profile.getId());
            Appearance initial = new Appearance(DefaultPlayerSkin.getDefaultSkin(profile.getId()), "human",
                    "slim".equals(DefaultPlayerSkin.getSkinModelName(profile.getId())));
            // Online information is useful even on offline-mode servers; prefer the saved
            // signed profile for long-term identity if its texture is available.
            if (info != null) initial = new Appearance(info.getSkinLocation(), "human", "slim".equals(info.getModelName()));
            Skin skin = new Skin(initial);
            skins.put(key.copy(), skin);
            try {
                mc.getSkinManager().registerSkins(profile, (type, location, texture) -> {
                    if (type == MinecraftProfileTexture.Type.SKIN) {
                        skin.appearance = new Appearance(location, "human", "slim".equals(texture.getMetadata("model")));
                    }
                }, true);
            } catch (RuntimeException ignored) { /* Keep vanilla fallback. */ }
            return skin.appearance;
        }
        ResourceLocation texture = ResourceLocation.tryParse(tag.getString(CopyAppearance.TEXTURE));
        String layout = tag.getString(CopyAppearance.LAYOUT);
        if (texture != null && "jujutsucraft".equals(texture.getNamespace())
                && texture.getPath().startsWith("textures/entities/")
                && !texture.getPath().contains("..")
                && (layout.equals("human") || layout.equals("jogo") || layout.equals("dagon2"))
                && Minecraft.getInstance().getResourceManager().getResource(texture).isPresent()) {
            return new Appearance(texture, layout, false);
        }
        return fallback();
    }
    private static Appearance fallback() { return new Appearance(FALLBACK, "human", false); }

    @Override public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack pose,
                                       MultiBufferSource buffers, int light, int overlay) {
        boolean arm = stack.is(ModItems.COPY_ARM.get());
        Appearance look = appearance(stack);
        String key = look.layout() + (arm ? ":arm" : ":leg") + (look.slim() ? ":slim" : ":wide");
        ModelPart part = parts.computeIfAbsent(key, ignored -> bake(look.layout(), arm, look.slim()));
        pose.pushPose();
        pose.translate(.5D, .5D, .5D);
        pose.scale(1F, -1F, 1F); // ModelPart uses model-space Y down.
        part.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(look.texture())), light, overlay);
        pose.popPose();
    }

    private static ModelPart bake(String layout, boolean arm, boolean slim) {
        MeshDefinition mesh = new MeshDefinition();
        CubeListBuilder cube = CubeListBuilder.create();
        int tw = 64, th = 64;
        switch (layout) {
            case "jogo" -> {
                tw = th = 80;
                // Main sleeve/trouser cubes from the Jogo UV layout, simplified for an item.
                if (arm) box(cube, 0, 57, 2, 9, 2, .75F);
                else box(cube, 32, 12, 4, 8, 4, .15F);
            }
            case "dagon2" -> {
                if (arm) box(cube, 42, 14, 5, 10, 6, -.25F);
                else box(cube, 44, 27, 5, 11, 5, .5F);
            }
            default -> {
                // Left-side vanilla UVs match JC's human.geo.json, including clothing overlays.
                float width = arm && slim ? 3 : 4;
                box(cube, arm ? 32 : 16, 48, width, 12, 4, 0F);
                box(cube, arm ? 48 : 0, 48, width, 12, 4, .25F);
            }
        }
        mesh.getRoot().addOrReplaceChild("token", cube, PartPose.ZERO);
        return LayerDefinition.create(mesh, tw, th).bakeRoot();
    }
    private static void box(CubeListBuilder cube, int u, int v, float width, float height, float depth, float inflate) {
        cube.texOffs(u, v).addBox(-width/2F, -height/2F, -depth/2F, width, height, depth, new CubeDeformation(inflate));
    }
}
