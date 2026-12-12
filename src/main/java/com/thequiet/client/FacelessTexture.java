package com.thequiet.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureUtil;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.util.ResourceLocation;

import java.awt.image.BufferedImage;
import java.io.InputStream;

/**
 * Takes the game's own Steve skin and wipes the face off it, at runtime,
 * so no Mojang texture is shipped with the mod.
 */
public final class FacelessTexture {
    private static ResourceLocation location;

    private FacelessTexture() {}

    public static ResourceLocation get() {
        if (location != null) return location;
        ResourceLocation steve = DefaultPlayerSkin.getDefaultSkinLegacy();
        try (InputStream in = Minecraft.getMinecraft().getResourceManager().getResource(steve).getInputStream()) {
            BufferedImage src = TextureUtil.readBufferedImage(in);
            BufferedImage img = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_ARGB);
            img.getGraphics().drawImage(src, 0, 0, null);
            int skin = 0xFFB4846D;
            for (int x = 8; x < 16; x++) {
                for (int y = 10; y < 16; y++) {
                    img.setRGB(x, y, skin); // blank face below the hairline
                }
                for (int y = 8; y < 16; y++) {
                    img.setRGB(x + 32, y, 0); // clear the hat layer over the face
                }
            }
            location = Minecraft.getMinecraft().getTextureManager()
                    .getDynamicTextureLocation("thequiet_faceless", new DynamicTexture(img));
        } catch (Exception e) {
            location = steve;
        }
        return location;
    }
}
