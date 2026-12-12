package com.thequiet.logic;

import com.thequiet.QuietConfig;
import com.thequiet.util.Visibility;
import com.thequiet.world.QuietData;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;

import java.util.Iterator;

/** Feature 6: every torch you place burns for 5 minutes, then vanishes when nobody is looking. */
public final class TorchManager {
    private TorchManager() {}

    public static void onPlace(World world, BlockPos pos) {
        World ow = DimensionManager.getWorld(0);
        if (ow == null || QuietData.day(ow) < 2) return;
        QuietData data = QuietData.get(ow);
        data.torches.add(new QuietData.TorchRec(world.provider.getDimension(), pos.toLong(), ow.getTotalWorldTime()));
        data.markDirty();
    }

    public static void tick(WorldServer ow, QuietData data) {
        long now = ow.getTotalWorldTime();
        if (now % 10 != 0 || data.torches.isEmpty()) return;
        long life = QuietConfig.torchLifetimeSeconds * 20L;
        boolean changed = false;
        Iterator<QuietData.TorchRec> it = data.torches.iterator();
        while (it.hasNext()) {
            QuietData.TorchRec r = it.next();
            if (now - r.placedAt < life) continue; // timer keeps running even while you are away
            WorldServer w = DimensionManager.getWorld(r.dim);
            if (w == null) continue;
            BlockPos pos = BlockPos.fromLong(r.pos);
            if (!w.isBlockLoaded(pos)) continue;
            if (w.getBlockState(pos).getBlock() != Blocks.TORCH) {
                it.remove();
                changed = true;
                continue;
            }
            if (Visibility.canAnyPlayerSee(w, pos)) continue;
            w.setBlockToAir(pos); // no drop, no sound
            it.remove();
            changed = true;
        }
        if (changed) data.markDirty();
    }
}
