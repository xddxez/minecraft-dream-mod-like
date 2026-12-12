package com.thequiet.client;

import com.thequiet.entity.EntityGiantSteve;
import net.minecraft.client.model.ModelPlayer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.util.ResourceLocation;

/** The giant: a faceless Steve scaled up 6 times, like the old Giant. */
public class RenderGiant extends RenderLiving<EntityGiantSteve> {

    public RenderGiant(RenderManager manager) {
        super(manager, new ModelPlayer(0.0F, false), 3.0F);
    }

    @Override
    protected void preRenderCallback(EntityGiantSteve entity, float partialTicks) {
        GlStateManager.scale(6.0F, 6.0F, 6.0F);
    }

    @Override
    protected boolean canRenderName(EntityGiantSteve entity) {
        return false;
    }

    @Override
    protected ResourceLocation getEntityTexture(EntityGiantSteve entity) {
        return FacelessTexture.get();
    }
}
