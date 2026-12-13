package com.thequiet;

import com.thequiet.logic.Afterlife;
import com.thequiet.logic.MazeRuntime;
import com.thequiet.net.HudMessage;
import com.thequiet.net.PerspectiveMessage;
import com.thequiet.net.ApiKeyMessage;
import com.thequiet.net.ShotPartMessage;
import com.thequiet.net.ShotRequestMessage;
import com.thequiet.net.StageMessage;
import com.thequiet.world.ModDimension;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.event.FMLServerStoppedEvent;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;

@Mod(modid = TheQuiet.MODID, name = TheQuiet.NAME, version = TheQuiet.VERSION, acceptedMinecraftVersions = "[1.12.2]")
public class TheQuiet {
    public static final String MODID = "thequiet";
    public static final String NAME = "The Quiet";
    public static final String VERSION = "2.4.2";

    public static final SimpleNetworkWrapper NET = NetworkRegistry.INSTANCE.newSimpleChannel(MODID);

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        ModDimension.register();
        NET.registerMessage(HudMessage.Handler.class, HudMessage.class, 0, Side.CLIENT);
        NET.registerMessage(PerspectiveMessage.Handler.class, PerspectiveMessage.class, 1, Side.SERVER);
        NET.registerMessage(StageMessage.Handler.class, StageMessage.class, 2, Side.CLIENT);
        NET.registerMessage(ShotRequestMessage.Handler.class, ShotRequestMessage.class, 3, Side.CLIENT);
        NET.registerMessage(ShotPartMessage.Handler.class, ShotPartMessage.class, 4, Side.SERVER);
        NET.registerMessage(ApiKeyMessage.Handler.class, ApiKeyMessage.class, 5, Side.SERVER);
    }

    @Mod.EventHandler
    public void serverStopped(FMLServerStoppedEvent event) {
        MazeRuntime.reset();
        Afterlife.reset();
        com.thequiet.ai.AiDirector.reset();
    }
}
