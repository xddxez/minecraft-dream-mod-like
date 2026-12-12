package com.thequiet.init;

import com.thequiet.TheQuiet;
import com.thequiet.entity.EntityGiantSteve;
import com.thequiet.entity.EntityHidden;
import com.thequiet.entity.EntityRaceVillager;
import com.thequiet.entity.EntityStar;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.EntityEntry;
import net.minecraftforge.fml.common.registry.EntityEntryBuilder;

@Mod.EventBusSubscriber(modid = TheQuiet.MODID)
public final class ModEntities {
    private ModEntities() {}

    @SubscribeEvent
    public static void register(RegistryEvent.Register<EntityEntry> event) {
        event.getRegistry().registerAll(
                EntityEntryBuilder.create().entity(EntityHidden.class)
                        .id(new ResourceLocation(TheQuiet.MODID, "entity"), 0)
                        .name(TheQuiet.MODID + ".entity").tracker(128, 2, true).build(),
                EntityEntryBuilder.create().entity(EntityStar.class)
                        .id(new ResourceLocation(TheQuiet.MODID, "star"), 1)
                        .name(TheQuiet.MODID + ".star").tracker(96, 1, true).build(),
                EntityEntryBuilder.create().entity(EntityGiantSteve.class)
                        .id(new ResourceLocation(TheQuiet.MODID, "giant"), 2)
                        .name(TheQuiet.MODID + ".giant").tracker(320, 1, true).build(),
                EntityEntryBuilder.create().entity(EntityRaceVillager.class)
                        .id(new ResourceLocation(TheQuiet.MODID, "race_villager"), 3)
                        .name(TheQuiet.MODID + ".race_villager").tracker(160, 2, true).build()
        );
    }
}
