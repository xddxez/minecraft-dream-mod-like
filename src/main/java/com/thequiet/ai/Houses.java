package com.thequiet.ai;

import net.minecraft.block.Block;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockLog;
import net.minecraft.block.BlockPlanks;
import net.minecraft.block.BlockWoodSlab;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;

import java.util.ArrayList;
import java.util.List;

/**
 * Finds houses near a player. Wood (logs, planks, wooden slabs or stairs) plus windows (glass or panes) and a
 * door within 20 blocks of each other is a house. Doors and windows with no wood near them is a cave house.
 */
public final class Houses {
    private static final int R = 20;
    private static final int MAX_LIST = 3000;

    private Houses() {}

    public static final class House {
        public final BlockPos door;
        public final boolean cave;
        public final int wood, windows;

        House(BlockPos door, boolean cave, int wood, int windows) {
            this.door = door;
            this.cave = cave;
            this.wood = wood;
            this.windows = windows;
        }
    }

    public static List<House> find(WorldServer ow, BlockPos center) {
        List<BlockPos> doors = new ArrayList<>(), wood = new ArrayList<>(), windows = new ArrayList<>();
        for (BlockPos q : BlockPos.getAllInBoxMutable(center.add(-R, -10, -R), center.add(R, 10, R))) {
            if (q.getY() < 1 || q.getY() > 255) continue;
            if (!ow.isBlockLoaded(q)) continue;
            IBlockState s = ow.getBlockState(q);
            Block b = s.getBlock();
            if (b == Blocks.AIR || b == Blocks.STONE || b == Blocks.DIRT || b == Blocks.GRASS) continue;
            if (b instanceof BlockDoor) {
                if (s.getValue(BlockDoor.HALF) == BlockDoor.EnumDoorHalf.LOWER) doors.add(q.toImmutable());
            } else if (isWindow(b)) {
                if (windows.size() < MAX_LIST) windows.add(q.toImmutable());
            } else if (isWood(b)) {
                if (wood.size() < MAX_LIST) wood.add(q.toImmutable());
            }
        }
        List<House> out = new ArrayList<>();
        for (BlockPos d : doors) {
            boolean dup = false;
            for (House h : out) if (h.door.distanceSq(d) < 8 * 8) dup = true;
            if (dup) continue; // one entry per building
            int w = count(windows, d), wd = count(wood, d);
            if (w == 0) continue;
            if (wd >= 6) out.add(new House(d, false, wd, w));
            else if (wd == 0) out.add(new House(d, true, 0, w));
            if (out.size() >= 6) break;
        }
        return out;
    }

    private static int count(List<BlockPos> list, BlockPos d) {
        int n = 0;
        for (BlockPos p : list) if (p.distanceSq(d) <= R * R) n++;
        return n;
    }

    private static boolean isWindow(Block b) {
        return b == Blocks.GLASS || b == Blocks.GLASS_PANE || b == Blocks.STAINED_GLASS || b == Blocks.STAINED_GLASS_PANE;
    }

    private static boolean isWood(Block b) {
        return b instanceof BlockLog || b instanceof BlockPlanks || b instanceof BlockWoodSlab
                || b == Blocks.OAK_STAIRS || b == Blocks.SPRUCE_STAIRS || b == Blocks.BIRCH_STAIRS
                || b == Blocks.JUNGLE_STAIRS || b == Blocks.ACACIA_STAIRS || b == Blocks.DARK_OAK_STAIRS;
    }

    /** For the report: one line per house. */
    public static void describe(WorldServer ow, BlockPos feet, StringBuilder sb) {
        List<House> hs = find(ow, feet);
        sb.append("Houses within 20 blocks:");
        if (hs.isEmpty()) {
            sb.append(" none\n");
            return;
        }
        sb.append("\n");
        for (House h : hs) {
            int dist = (int) Math.sqrt(h.door.distanceSq(feet));
            boolean inside = dist <= 6 && !ow.canSeeSky(feet.up());
            sb.append("  ").append(h.cave ? "cave house" : "house").append(", door at ")
                    .append(h.door.getX()).append(" ").append(h.door.getY()).append(" ").append(h.door.getZ())
                    .append(", ").append(h.windows).append(" window blocks")
                    .append(h.cave ? ", no wood" : ", " + h.wood + " wood blocks")
                    .append(", ").append(dist).append("m away")
                    .append(inside ? ", player is probably inside" : "").append("\n");
        }
    }
}
