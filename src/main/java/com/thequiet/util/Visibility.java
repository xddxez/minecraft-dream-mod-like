package com.thequiet.util;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/** Server-side guess at whether any player can currently see a block. */
public final class Visibility {
    /** Cosine of the half-angle of the view cone (about 72 degrees each side, wider than any normal FOV). */
    private static final double CONE = 0.30;
    private static final double MAX_DIST = 160.0;
    private static final double[][] OFFSETS = {
            {0, 0, 0}, {0.42, 0, 0}, {-0.42, 0, 0}, {0, 0.42, 0}, {0, -0.42, 0}, {0, 0, 0.42}, {0, 0, -0.42}
    };

    private Visibility() {}

    public static boolean canAnyPlayerSee(World world, BlockPos pos) {
        for (EntityPlayer player : world.playerEntities) {
            if (canSee(world, player, pos)) {
                return true;
            }
        }
        return false;
    }

    public static boolean canSee(World world, EntityPlayer player, BlockPos pos) {
        Vec3d eye = player.getPositionEyes(1.0F);
        Vec3d center = new Vec3d(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        Vec3d to = center.subtract(eye);
        double dist = to.length();
        if (dist > MAX_DIST) {
            return false;
        }
        if (dist < 2.0) {
            return true; // right next to you counts as seen
        }
        Vec3d look = player.getLook(1.0F);
        if (look.dotProduct(to.scale(1.0 / dist)) < CONE) {
            return false;
        }
        for (double[] o : OFFSETS) {
            Vec3d target = center.add(o[0], o[1], o[2]);
            RayTraceResult hit = world.rayTraceBlocks(eye, target, false, true, false);
            if (hit == null || hit.typeOfHit == RayTraceResult.Type.MISS || pos.equals(hit.getBlockPos())) {
                return true;
            }
        }
        return false;
    }
}
