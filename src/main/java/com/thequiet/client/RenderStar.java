package com.thequiet.client;

import com.thequiet.entity.EntityStar;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelPlayer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.ResourceLocation;

/** "*": the real player model, walking and swinging its arms like a player, every pixel black. */
public class RenderStar extends RenderLiving<EntityStar> {
    private static ResourceLocation texture;

    public RenderStar(RenderManager manager) {
        super(manager, new ModelPlayer(0.0F, false), 0.5F);
    }

    @Override
    protected ResourceLocation getEntityTexture(EntityStar entity) {
        if (texture == null) {
            DynamicTexture tex = new DynamicTexture(64, 64);
            int[] px = tex.getTextureData();
            for (int y = 0; y < 64; y++) {
                for (int x = 0; x < 64; x++) {
                    boolean overlay = (y < 16 && x >= 32)            // hat
                            || (y >= 32 && y < 48 && x < 56)          // jacket, sleeve and trouser layers
                            || (y >= 48 && (x < 16 || x >= 48));      // left arm and leg layers
                    px[y * 64 + x] = overlay ? 0 : 0xFF000000;
                }
            }
            tex.updateDynamicTexture();
            texture = Minecraft.getMinecraft().getTextureManager().getDynamicTextureLocation("thequiet_star", tex);
        }
        return texture;
    }

    /** Same size as a real player. */
    @Override
    protected void preRenderCallback(EntityStar entity, float partialTicks) {
        GlStateManager.scale(0.9375F, 0.9375F, 0.9375F);
    }
}
