package com.thequiet.util;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ITeleporter;

/** Moves a player to an exact spot, in any dimension, with no portal. */
public final class Teleport {
    private Teleport() {}

    public static void to(EntityPlayerMP player, int dim, double x, double y, double z, float yaw) {
        if (player.dimension != dim) {
            player.changeDimension(dim, new ITeleporter() {
                @Override
                public void placeEntity(World world, Entity entity, float y0) {
                    entity.setLocationAndAngles(x, y, z, yaw, 0F);
                    entity.motionX = entity.motionY = entity.motionZ = 0;
                }
            });
        }
        player.connection.setPlayerLocation(x, y, z, yaw, 0F);
        player.motionX = player.motionY = player.motionZ = 0;
        player.fallDistance = 0;
    }
}
