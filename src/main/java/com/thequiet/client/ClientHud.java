package com.thequiet.client;

import com.thequiet.TheQuiet;
import com.thequiet.world.MazeLayout;
import com.thequiet.world.WorldProviderPlank;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraftforge.client.event.EntityViewRenderEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;

/** The 5:00 timer, the lever-finder-5000's word, and the fog around the bridge. */
@Mod.EventBusSubscriber(modid = TheQuiet.MODID, value = Side.CLIENT)
public final class ClientHud {
    private static final String[] WORDS = {"very cold", "cold", "warm", "hot", "lava"};
    private static final int[] COLORS = {0x7FDBFF, 0x5599FF, 0xFFD27F, 0xFF8C1A, 0xFF2A00};

    private static int seconds = -1;
    private static int word = -1;
    private static long lastMessage;

    private ClientHud() {}

    /** Called from the network thread. */
    public static void receive(int s, int w) {
        Minecraft.getMinecraft().addScheduledTask(() -> {
            seconds = s;
            word = w;
            lastMessage = System.currentTimeMillis();
        });
    }

    private static boolean inPlanks(Minecraft mc) {
        return mc.world != null && mc.world.provider instanceof WorldProviderPlank;
    }

    @SubscribeEvent
    public static void onOverlay(RenderGameOverlayEvent.Post event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.ALL) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (!inPlanks(mc) || mc.player == null) return;
        if (System.currentTimeMillis() - lastMessage > 2000) return; // nothing new from the server
        ScaledResolution res = event.getResolution();
        FontRenderer font = mc.fontRenderer;
        int w = res.getScaledWidth(), h = res.getScaledHeight();

        if (seconds >= 0) {
            String t = String.format("%d:%02d", seconds / 60, seconds % 60);
            int color = seconds < 60 ? 0xFF3030 : 0xFFFFFF;
            font.drawStringWithShadow(t, (w - font.getStringWidth(t)) / 2f, 3, color);
        }
        if (word >= 0 && word < WORDS.length) {
            String s = WORDS[word];
            float scale = 0.8F;
            GlStateManager.pushMatrix();
            GlStateManager.scale(scale, scale, 1F);
            float x = (w / scale - font.getStringWidth(s)) / 2f;
            float y = (h - 70) / scale;
            font.drawStringWithShadow(s, x, y, COLORS[word]);
            GlStateManager.popMatrix();
        }
    }

    private static boolean nearBridge(Minecraft mc) {
        return inPlanks(mc) && mc.player != null && mc.player.posX < -MazeLayout.R - 1
                && Math.abs(mc.player.posX) < 5000 && Math.abs(mc.player.posZ) < 5000;
    }

    @SubscribeEvent
    public static void onFogDensity(EntityViewRenderEvent.FogDensity event) {
        if (!nearBridge(Minecraft.getMinecraft())) return;
        GlStateManager.setFog(GlStateManager.FogMode.EXP);
        event.setDensity(0.022F);
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onFogColors(EntityViewRenderEvent.FogColors event) {
        if (!nearBridge(Minecraft.getMinecraft())) return;
        event.setRed(0.55F);
        event.setGreen(0.64F);
        event.setBlue(0.68F);
    }
}
