package com.thequiet.client;

import com.thequiet.TheQuiet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.WorldProvider;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;

/** Applies the black moon and the glitched textures the server says you have earned. */
@Mod.EventBusSubscriber(modid = TheQuiet.MODID, value = Side.CLIENT)
public final class AfterlifeClient {
    private static final ResourceLocation MOON = new ResourceLocation("textures/environment/moon_phases.png");
    private static final BlackMoonSky SKY = new BlackMoonSky();

    private static volatile int stage;
    private static boolean moonSwapped;

    private AfterlifeClient() {}

    /** Called from the network thread. */
    public static void receive(int s) {
        stage = s;
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world == null) {
            stage = 0;
            setMoon(mc, false);
            TextureGlitch.restore(mc);
            return;
        }
        WorldProvider provider = mc.world.provider;
        int st = provider.getDimension() == 0 ? stage : 0;

        if (st >= 2) {
            if (provider.getSkyRenderer() != SKY) provider.setSkyRenderer(SKY);
        } else if (provider.getSkyRenderer() == SKY) {
            provider.setSkyRenderer(null);
        }
        setMoon(mc, st >= 2);

        if (st >= 3) {
            if (!TextureGlitch.isActive(mc)) TextureGlitch.apply(mc);
        } else {
            TextureGlitch.restore(mc);
        }
    }

    /** Hides the vanilla moon behind a blank texture, or brings it back. */
    private static void setMoon(Minecraft mc, boolean blank) {
        if (blank == moonSwapped) return;
        TextureManager tm = mc.getTextureManager();
        if (blank) {
            DynamicTexture empty = new DynamicTexture(128, 64);
            empty.updateDynamicTexture(); // all pixels see-through
            tm.loadTexture(MOON, empty);
        } else {
            tm.deleteTexture(MOON); // reloads from the resource pack next time it is used
        }
        moonSwapped = blank;
    }
}
