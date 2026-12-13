package com.thequiet.client;

import com.thequiet.TheQuiet;
import com.thequiet.net.HudMessage;
import com.thequiet.net.PerspectiveMessage;
import com.thequiet.world.MazeLayout;
import com.thequiet.world.MazeStructures;
import com.thequiet.world.WorldProviderPlank;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.client.event.EntityViewRenderEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import org.lwjgl.opengl.GL11;

/**
 * Everything drawn on your screen in the planks: the 5:00 timer, the 30-second escape timer,
 * the "*" tracker, the lever-finder-5000's word, the exit outline through the walls,
 * and the fog around the bridge. Also tells the server when you switch camera in the hallway.
 */
@Mod.EventBusSubscriber(modid = TheQuiet.MODID, value = Side.CLIENT)
public final class ClientHud {
    private static final String[] WORDS = {"very cold", "cold", "warm", "hot", "lava"};
    private static final int[] COLORS = {0x7FDBFF, 0x5599FF, 0xFFD27F, 0xFF8C1A, 0xFF2A00};
    private static final int WHITE = 0xFFFFFF, RED = 0xFF3030;

    private static int mode = HudMessage.NONE;
    private static int value;
    private static int word = -1;
    private static boolean outline;
    private static long lastMessage;
    private static boolean sentPerspective;

    private ClientHud() {}

    /** Called from the network thread. */
    public static void receive(int m, int v, int w, boolean o) {
        Minecraft.getMinecraft().addScheduledTask(() -> {
            mode = m;
            value = v;
            word = w;
            outline = o;
            lastMessage = System.currentTimeMillis();
        });
    }

    private static boolean inPlanks(Minecraft mc) {
        return mc.world != null && mc.world.provider instanceof WorldProviderPlank;
    }

    private static boolean fresh() {
        return System.currentTimeMillis() - lastMessage <= 2000;
    }

    @SubscribeEvent
    public static void onOverlay(RenderGameOverlayEvent.Post event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.ALL) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || !fresh()) return;
        if (!inPlanks(mc) && mode != HudMessage.GAME_TIMER) return;
        ScaledResolution res = event.getResolution();
        FontRenderer font = mc.fontRenderer;
        int w = res.getScaledWidth(), h = res.getScaledHeight();

        String top = null;
        int color = WHITE;
        if (mode == HudMessage.MAZE_TIMER) {
            top = String.format("%d:%02d", value / 60, value % 60);
            color = value < 60 ? RED : WHITE;
        } else if (mode == HudMessage.ESCAPE_TIMER) {
            top = String.format("%d:%02d", value / 60, value % 60);
            color = value <= 10 ? RED : WHITE;
        } else if (mode == HudMessage.GAME_TIMER) {
            top = String.format("%d:%02d", value / 60, value % 60);
            color = RED;
        } else if (mode == HudMessage.TRACKER) {
            top = "im " + value + " blocks away from you";
            color = RED;
        }
        if (top != null) font.drawStringWithShadow(top, (w - font.getStringWidth(top)) / 2f, 3, color);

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

    /** The maze exit, outlined in white and drawn through every wall once the lever is pulled. */
    @SubscribeEvent
    public static void onRenderWorld(RenderWorldLastEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (!outline || !inPlanks(mc) || !fresh()) return;
        Entity v = mc.getRenderViewEntity();
        if (v == null) return;
        float pt = event.getPartialTicks();
        double vx = v.lastTickPosX + (v.posX - v.lastTickPosX) * pt;
        double vy = v.lastTickPosY + (v.posY - v.lastTickPosY) * pt;
        double vz = v.lastTickPosZ + (v.posZ - v.lastTickPosZ) * pt;
        BlockPos d = MazeStructures.BASEMENT_DOOR;
        AxisAlignedBB box = new AxisAlignedBB(d.getX(), d.getY(), d.getZ(), d.getX() + 1, d.getY() + 2, d.getZ() + 1)
                .grow(0.05).offset(-vx, -vy, -vz);

        // Put every setting back exactly as it was. Before 2.5.0 this turned fog ON afterwards (it is off at this
        // point of the frame), so the hand, the HUD and the vignette drew in fog colour: a grey screen after the lever.
        boolean fog = GL11.glIsEnabled(GL11.GL_FOG);
        boolean lighting = GL11.glIsEnabled(GL11.GL_LIGHTING);
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
        boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        boolean texture = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
        GlStateManager.pushMatrix();
        GlStateManager.disableDepth();
        GlStateManager.disableTexture2D();
        GlStateManager.disableLighting();
        GlStateManager.disableFog();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ZERO);
        GlStateManager.glLineWidth(4.0F);
        RenderGlobal.drawSelectionBoundingBox(box, 1F, 1F, 1F, 1F);
        GlStateManager.glLineWidth(1.0F);
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ZERO);
        if (!blend) GlStateManager.disableBlend();
        if (fog) GlStateManager.enableFog();
        if (lighting) GlStateManager.enableLighting();
        if (texture) GlStateManager.enableTexture2D();
        if (depth) GlStateManager.enableDepth();
        GlStateManager.popMatrix();
    }

    /** In the cobblestone hallway, switching out of first person tells the server once. */
    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || !inPlanks(mc)
                || !MazeStructures.inHallway(mc.player.posX, mc.player.posY, mc.player.posZ)) {
            sentPerspective = false;
            return;
        }
        if (mc.gameSettings.thirdPersonView != 0 && !sentPerspective) {
            sentPerspective = true;
            TheQuiet.NET.sendToServer(new PerspectiveMessage());
        }
    }

    private static boolean nearBridge(Minecraft mc) {
        if (!inPlanks(mc) || mc.player == null) return false;
        double x = mc.player.posX, y = mc.player.posY, z = mc.player.posZ;
        if (MazeStructures.inHallway(x, y, z)) return false; // the hallway is clear, lit by torches
        return x < -MazeLayout.R - 1 && Math.abs(x) < 5000 && Math.abs(z) < 5000;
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
