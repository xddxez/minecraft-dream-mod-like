package com.thequiet.client;

import com.thequiet.entity.EntityRaceVillager;
import net.minecraft.client.model.ModelVillager;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.util.ResourceLocation;

/** A villager. Once caught it turns black, a husk of itself. */
public class RenderRaceVillager extends RenderLiving<EntityRaceVillager> {
    private static final ResourceLocation[] SKINS = {
            new ResourceLocation("textures/entity/villager/farmer.png"),
            new ResourceLocation("textures/entity/villager/librarian.png"),
            new ResourceLocation("textures/entity/villager/priest.png"),
            new ResourceLocation("textures/entity/villager/smith.png"),
            new ResourceLocation("textures/entity/villager/butcher.png"),
    };

    public RenderRaceVillager(RenderManager manager) {
        super(manager, new ModelVillager(0.0F), 0.5F);
    }

    @Override
    protected void preRenderCallback(EntityRaceVillager entity, float partialTicks) {
        GlStateManager.scale(0.9375F, 0.9375F, 0.9375F);
        if (entity.isEliminated()) {
            GlStateManager.color(0.05F, 0.05F, 0.05F, 1.0F);
        }
    }

    @Override
    public void doRender(EntityRaceVillager entity, double x, double y, double z, float entityYaw, float partialTicks) {
        super.doRender(entity, x, y, z, entityYaw, partialTicks);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    @Override
    protected boolean canRenderName(EntityRaceVillager entity) {
        return false;
    }

    @Override
    protected ResourceLocation getEntityTexture(EntityRaceVillager entity) {
        return SKINS[Math.abs(entity.getEntityId()) % SKINS.length];
    }
}
