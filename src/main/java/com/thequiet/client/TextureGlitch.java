package com.thequiet.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.texture.TextureUtil;
import net.minecraft.client.resources.IResource;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.util.ResourceLocation;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Inside the monument nothing looks right: block and item textures are swapped with each other
 * and some are recoloured, like two texture packs mixed together. Undone when you leave the world.
 */
public final class TextureGlitch {
    private static final List<Tile> GLITCHED = new ArrayList<>();
    private static boolean active;
    private static int atlasId = -1;

    private TextureGlitch() {}

    private static final class Tile {
        final TextureAtlasSprite sprite;
        final int[] original;
        int[] shown;

        Tile(TextureAtlasSprite sprite, int[] original) {
            this.sprite = sprite;
            this.original = original;
        }
    }

    public static boolean isActive(Minecraft mc) {
        // A resource reload rebuilds the atlas, which wipes the glitch: put it back.
        if (active && mc.getTextureMapBlocks().getGlTextureId() != atlasId) {
            active = false;
            GLITCHED.clear();
        }
        return active;
    }

    public static void apply(Minecraft mc) {
        active = true;
        TextureMap map = mc.getTextureMapBlocks();
        atlasId = map.getGlTextureId();
        GLITCHED.clear();
        IResourceManager rm = mc.getResourceManager();
        Map<Long, List<Tile>> bySize = new HashMap<>();
        for (TextureAtlasSprite s : sprites(map)) {
            if (s.hasAnimationMetadata() || s.getFrameCount() > 1) continue;
            int w = s.getIconWidth(), h = s.getIconHeight();
            if (w <= 0 || h <= 0) continue;
            int[] px = load(rm, s.getIconName(), w, h);
            if (px == null) continue;
            Tile t = new Tile(s, px);
            bySize.computeIfAbsent(((long) w << 32) | h, k -> new ArrayList<>()).add(t);
        }
        Random rnd = new Random();
        GlStateManager.bindTexture(atlasId);
        for (List<Tile> group : bySize.values()) {
            List<int[]> pool = new ArrayList<>();
            for (Tile t : group) pool.add(t.original);
            Collections.shuffle(pool, rnd);
            for (int i = 0; i < group.size(); i++) {
                Tile t = group.get(i);
                int[] px = pool.get(i).clone();
                if (rnd.nextFloat() < 0.45F) recolour(px, rnd.nextInt(4));
                t.shown = px;
                if (upload(mc, t.sprite, px)) GLITCHED.add(t);
            }
        }
    }

    public static void restore(Minecraft mc) {
        if (!active) return;
        active = false;
        if (mc.getTextureMapBlocks().getGlTextureId() == atlasId) {
            GlStateManager.bindTexture(atlasId);
            for (Tile t : GLITCHED) upload(mc, t.sprite, t.original);
        }
        GLITCHED.clear();
    }

    /** The sprites on the block atlas, found without relying on a field name. */
    @SuppressWarnings("unchecked")
    private static Collection<TextureAtlasSprite> sprites(TextureMap map) {
        Collection<TextureAtlasSprite> best = Collections.emptyList();
        for (Field f : TextureMap.class.getDeclaredFields()) {
            if (!Map.class.isAssignableFrom(f.getType())) continue;
            try {
                f.setAccessible(true);
                Map<?, ?> m = (Map<?, ?>) f.get(map);
                if (m == null || m.isEmpty()) continue;
                if (!(m.values().iterator().next() instanceof TextureAtlasSprite)) continue;
                if (m.size() > best.size()) best = new ArrayList<>((Collection<TextureAtlasSprite>) m.values());
            } catch (Exception ignored) {
            }
        }
        return best;
    }

    private static int[] load(IResourceManager rm, String iconName, int w, int h) {
        ResourceLocation name = new ResourceLocation(iconName);
        ResourceLocation file = new ResourceLocation(name.getResourceDomain(), "textures/" + name.getResourcePath() + ".png");
        try (IResource res = rm.getResource(file)) {
            BufferedImage img = ImageIO.read(res.getInputStream());
            if (img == null || img.getWidth() != w || img.getHeight() < h) return null;
            int[] px = new int[w * h];
            img.getRGB(0, 0, w, h, px, 0, w);
            return px;
        } catch (Exception e) {
            return null;
        }
    }

    private static boolean upload(Minecraft mc, TextureAtlasSprite s, int[] px) {
        try {
            int levels = mc.gameSettings.mipmapLevels;
            int[][] data = new int[levels + 1][];
            data[0] = px;
            if (levels > 0) data = TextureUtil.generateMipmapData(levels, s.getIconWidth(), data);
            TextureUtil.uploadTextureMipmap(data, s.getIconWidth(), s.getIconHeight(), s.getOriginX(), s.getOriginY(), false, false);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** Colours from the wrong pack: channels swapped, inverted, burnt or washed out. */
    private static void recolour(int[] px, int kind) {
        for (int i = 0; i < px.length; i++) {
            int c = px[i];
            int a = c >>> 24, r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
            int nr, ng, nb;
            switch (kind) {
                case 0: nr = g; ng = b; nb = r; break;
                case 1: nr = 255 - r; ng = 255 - g; nb = 255 - b; break;
                case 2: nr = Math.min(255, r * 2); ng = g / 2; nb = b / 3; break;
                default:
                    int grey = (r * 30 + g * 59 + b * 11) / 100;
                    nr = grey / 2; ng = Math.min(255, grey + 40); nb = Math.min(255, grey + 90);
            }
            px[i] = (a << 24) | (nr << 16) | (ng << 8) | nb;
        }
    }
}
