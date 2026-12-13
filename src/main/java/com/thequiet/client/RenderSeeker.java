package com.thequiet.client;

import com.thequiet.entity.EntitySeeker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelPlayer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.entity.layers.LayerRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.ResourceLocation;

import java.util.Random;

/**
 * The hide and seek being: a player shape stretched tall and thin, pitch black, twitching,
 * with two small red eyes that glow in the dark.
 */
public class RenderSeeker extends RenderLiving<EntitySeeker> {
    private static ResourceLocation body, eyes;
    private final Random rand = new Random();

    public RenderSeeker(RenderManager manager) {
        super(manager, new ModelPlayer(0.0F, false), 0.0F);
        addLayer(new Eyes());
    }

    private static ResourceLocation make(String name, boolean eyesOnly) {
        DynamicTexture tex = new DynamicTexture(64, 64);
        int[] px = tex.getTextureData();
        for (int y = 0; y < 64; y++) {
            for (int x = 0; x < 64; x++) {
                boolean overlay = (y < 16 && x >= 32)            // hat
                        || (y >= 32 && y < 48 && x < 56)          // jacket, sleeve and trouser layers
                        || (y >= 48 && (x < 16 || x >= 48));      // left arm and leg layers
                boolean eye = y == 12 && (x == 9 || x == 14);     // face: one pixel each side
                if (eyesOnly) px[y * 64 + x] = eye ? 0xFFFF1010 : 0;
                else px[y * 64 + x] = overlay ? 0 : (eye ? 0xFF8A0000 : 0xFF000000);
            }
        }
        tex.updateDynamicTexture();
        return Minecraft.getMinecraft().getTextureManager().getDynamicTextureLocation(name, tex);
    }

    @Override
    protected ResourceLocation getEntityTexture(EntitySeeker entity) {
        if (body == null) body = make("thequiet_seeker", false);
        return body;
    }

    /** Tall and thin (about 2.6 blocks), never quite still. */
    @Override
    protected void preRenderCallback(EntitySeeker entity, float partialTicks) {
        float j = 0.04F;
        GlStateManager.translate((rand.nextFloat() - 0.5F) * j, (rand.nextFloat() - 0.5F) * j, (rand.nextFloat() - 0.5F) * j);
        GlStateManager.scale(0.7F, 1.38F, 0.7F);
    }

    @Override
    protected boolean canRenderName(EntitySeeker entity) {
        return false;
    }

    /** The eyes, drawn at full brightness like an enderman's. */
    private class Eyes implements LayerRenderer<EntitySeeker> {
        @Override
        public void doRenderLayer(EntitySeeker e, float limbSwing, float limbSwingAmount, float partialTicks,
                                  float ageInTicks, float netHeadYaw, float headPitch, float scale) {
            if (eyes == null) eyes = make("thequiet_seeker_eyes", true);
            bindTexture(eyes);
            GlStateManager.enableBlend();
            GlStateManager.disableAlpha();
            GlStateManager.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE);
            GlStateManager.disableLighting();
            GlStateManager.depthMask(true);
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            Minecraft.getMinecraft().entityRenderer.setupFogColor(true);
            getMainModel().render(e, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch, scale);
            Minecraft.getMinecraft().entityRenderer.setupFogColor(false);
            setLightmap(e);
            GlStateManager.enableLighting();
            GlStateManager.enableAlpha();
            GlStateManager.disableBlend();
        }

        @Override
        public boolean shouldCombineTextures() {
            return false;
        }
    }
}
