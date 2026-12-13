package com.thequiet.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.world.WorldProvider;
import net.minecraftforge.client.IRenderHandler;

/**
 * The normal sky, but the moon is solid black with a 2x2 pixel red dot in the middle.
 * The vanilla moon texture is swapped for a blank one (see AfterlifeClient), so only this one shows.
 */
public class BlackMoonSky extends IRenderHandler {
    /** One pixel of the vanilla moon texture, in sky units (a 32 pixel cell is drawn 40 wide). */
    private static final float PX = 1.25F;
    private static final float MOON = 8 * PX;   // 16 pixels across
    private static final float DOT = 1 * PX;    // 2 pixels across

    @Override
    public void render(float partialTicks, WorldClient world, Minecraft mc) {
        WorldProvider provider = world.provider;
        provider.setSkyRenderer(null);
        try {
            mc.renderGlobal.renderSky(partialTicks, 2);
        } finally {
            provider.setSkyRenderer(this);
        }

        GlStateManager.pushMatrix();
        GlStateManager.disableTexture2D();
        GlStateManager.disableFog();
        GlStateManager.disableAlpha();
        GlStateManager.disableBlend();
        GlStateManager.disableCull();
        GlStateManager.depthMask(false);
        GlStateManager.rotate(-90.0F, 0.0F, 1.0F, 0.0F);
        GlStateManager.rotate(world.getCelestialAngle(partialTicks) * 360.0F, 1.0F, 0.0F, 0.0F);

        GlStateManager.color(0.0F, 0.0F, 0.0F, 1.0F);
        quad(MOON, -100.0);
        GlStateManager.color(1.0F, 0.0F, 0.0F, 1.0F);
        quad(DOT, -99.5);

        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.depthMask(true);
        GlStateManager.enableCull();
        GlStateManager.enableAlpha();
        GlStateManager.enableTexture2D();
        GlStateManager.enableFog();
        GlStateManager.popMatrix();
    }

    private static void quad(float s, double y) {
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(7, DefaultVertexFormats.POSITION);
        buf.pos(-s, y, s).endVertex();
        buf.pos(s, y, s).endVertex();
        buf.pos(s, y, -s).endVertex();
        buf.pos(-s, y, -s).endVertex();
        tess.draw();
    }
}
