package com.thequiet.init;

import com.thequiet.TheQuiet;
import com.thequiet.item.ItemLeverFinder;
import net.minecraft.item.Item;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

@Mod.EventBusSubscriber(modid = TheQuiet.MODID)
public final class ModItems {
    public static final Item LEVER_FINDER = new ItemLeverFinder();

    private ModItems() {}

    @SubscribeEvent
    public static void register(RegistryEvent.Register<Item> event) {
        event.getRegistry().register(LEVER_FINDER);
    }
}
