package com.thequiet.init;

import com.thequiet.TheQuiet;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundEvent;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

@Mod.EventBusSubscriber(modid = TheQuiet.MODID)
public final class ModSounds {
    /** Silent sound whose subtitle reads "entities:hidden:watching". */
    public static final SoundEvent WATCHING = make("watching");
    /** Silent sound whose subtitle reads "entities:screaming". */
    public static final SoundEvent SCREAMING = make("screaming");

    private ModSounds() {}

    private static SoundEvent make(String name) {
        ResourceLocation id = new ResourceLocation(TheQuiet.MODID, name);
        return new SoundEvent(id).setRegistryName(id);
    }

    @SubscribeEvent
    public static void register(RegistryEvent.Register<SoundEvent> event) {
        event.getRegistry().registerAll(WATCHING, SCREAMING);
    }
}
