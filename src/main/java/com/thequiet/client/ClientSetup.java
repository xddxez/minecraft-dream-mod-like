package com.thequiet.client;

import com.thequiet.TheQuiet;
import com.thequiet.entity.EntityGiantSteve;
import com.thequiet.entity.EntityHidden;
import com.thequiet.entity.EntityRaceVillager;
import com.thequiet.entity.EntityStar;
import com.thequiet.init.ModItems;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.fml.client.registry.RenderingRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;

@Mod.EventBusSubscriber(modid = TheQuiet.MODID, value = Side.CLIENT)
public final class ClientSetup {
    private ClientSetup() {}

    @SubscribeEvent
    public static void onModels(ModelRegistryEvent event) {
        RenderingRegistry.registerEntityRenderingHandler(EntityHidden.class, RenderNothing::new);
        RenderingRegistry.registerEntityRenderingHandler(EntityStar.class, RenderStar::new);
        RenderingRegistry.registerEntityRenderingHandler(EntityGiantSteve.class, RenderGiant::new);
        RenderingRegistry.registerEntityRenderingHandler(EntityRaceVillager.class, RenderRaceVillager::new);
        ModelLoader.setCustomModelResourceLocation(ModItems.LEVER_FINDER, 0,
                new ModelResourceLocation(ModItems.LEVER_FINDER.getRegistryName(), "inventory"));
    }
}
