package com.thequiet.util;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.Random;

/** Finds a place to stand a set distance away from someone. */
public final class Spots {
    private Spots() {}

    private static boolean standable(World w, BlockPos p) {
        IBlockState below = w.getBlockState(p.down());
        return below.isSideSolid(w, p.down(), EnumFacing.UP)
                && w.isAirBlock(p) && w.isAirBlock(p.up()) && w.isAirBlock(p.up(2));
    }

    public static BlockPos near(World w, Entity around, double dist, Random rand) {
        int baseY = (int) Math.floor(around.posY);
        for (int tries = 0; tries < 40; tries++) {
            double a = rand.nextDouble() * Math.PI * 2;
            int x = (int) Math.floor(around.posX + Math.cos(a) * dist);
            int z = (int) Math.floor(around.posZ + Math.sin(a) * dist);
            for (int i = 0; i <= 24; i++) {
                int dy = (i % 2 == 0) ? i / 2 : -(i + 1) / 2;
                BlockPos p = new BlockPos(x, baseY + dy, z);
                if (p.getY() > 1 && p.getY() < 250 && standable(w, p)) {
                    return p;
                }
            }
        }
        double a = rand.nextDouble() * Math.PI * 2;
        return w.getTopSolidOrLiquidBlock(new BlockPos(around.posX + Math.cos(a) * dist, 0, around.posZ + Math.sin(a) * dist));
    }
}
