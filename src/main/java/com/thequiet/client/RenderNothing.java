package com.thequiet.client;

import com.thequiet.entity.EntityHidden;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.util.ResourceLocation;

import javax.annotation.Nullable;

/** Draws nothing at all. Only the debug hitbox (F3+B) shows where the entity is. */
public class RenderNothing extends Render<EntityHidden> {

    public RenderNothing(RenderManager manager) {
        super(manager);
        this.shadowSize = 0.0F;
    }

    @Override
    public void doRender(EntityHidden entity, double x, double y, double z, float entityYaw, float partialTicks) {
        // nothing to see
    }

    @Override
    protected boolean canRenderName(EntityHidden entity) {
        return false;
    }

    @Nullable
    @Override
    protected ResourceLocation getEntityTexture(EntityHidden entity) {
        return null;
    }
}
