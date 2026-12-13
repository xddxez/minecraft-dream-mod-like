package com.thequiet.client;

import com.thequiet.QuietConfig;
import com.thequiet.TheQuiet;
import com.thequiet.net.ShotPartMessage;
import net.minecraft.client.Minecraft;
import net.minecraft.util.ScreenShotHelper;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.Arrays;

/** Takes one small picture of the screen when the server asks, if this game allows it, and sends it in pieces. */
public final class ScreenGrab {
    private static final int WIDTH = 480;
    private static long last;

    private ScreenGrab() {}

    public static void request(int request) {
        Minecraft mc = Minecraft.getMinecraft();
        mc.addScheduledTask(() -> {
            long now = System.currentTimeMillis();
            if (!QuietConfig.sendScreenPictures || mc.world == null || now - last < 5000) {
                TheQuiet.NET.sendToServer(new ShotPartMessage(request, 0, 0, new byte[0]));
                return;
            }
            last = now;
            BufferedImage full;
            try {
                full = ScreenShotHelper.createScreenshot(mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            } catch (Throwable t) {
                TheQuiet.NET.sendToServer(new ShotPartMessage(request, 0, 0, new byte[0]));
                return;
            }
            Thread t = new Thread(() -> {
                byte[] jpg = encode(full);
                mc.addScheduledTask(() -> send(request, jpg));
            }, "TheQuiet-ScreenGrab");
            t.setDaemon(true);
            t.start();
        });
    }

    private static byte[] encode(BufferedImage full) {
        try {
            int w = Math.min(WIDTH, full.getWidth());
            int h = Math.max(1, full.getHeight() * w / full.getWidth());
            BufferedImage small = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = small.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(full, 0, 0, w, h, null);
            g.dispose();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(small, "jpg", out);
            return out.toByteArray();
        } catch (Throwable t) {
            return new byte[0];
        }
    }

    private static void send(int request, byte[] jpg) {
        int parts = (jpg.length + ShotPartMessage.MAX_PART - 1) / ShotPartMessage.MAX_PART;
        if (jpg.length == 0 || parts > 20) {
            TheQuiet.NET.sendToServer(new ShotPartMessage(request, 0, 0, new byte[0]));
            return;
        }
        for (int i = 0; i < parts; i++) {
            int from = i * ShotPartMessage.MAX_PART;
            byte[] piece = Arrays.copyOfRange(jpg, from, Math.min(jpg.length, from + ShotPartMessage.MAX_PART));
            TheQuiet.NET.sendToServer(new ShotPartMessage(request, i, parts, piece));
        }
    }
}
