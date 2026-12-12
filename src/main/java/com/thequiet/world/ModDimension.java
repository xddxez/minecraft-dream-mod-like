package com.thequiet.world;

import com.thequiet.QuietConfig;
import net.minecraft.world.DimensionType;
import net.minecraftforge.common.DimensionManager;

public final class ModDimension {
    public static DimensionType TYPE;

    private ModDimension() {}

    public static int id() {
        return QuietConfig.dimensionId;
    }

    public static void register() {
        TYPE = DimensionType.register("thequiet_planks", "_thequiet_planks", id(), WorldProviderPlank.class, false);
        DimensionManager.registerDimension(id(), TYPE);
    }
}
