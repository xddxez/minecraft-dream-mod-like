package com.thequiet.world;

import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockStairs;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemDoor;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import static com.thequiet.world.MazeLayout.FLOOR;
import static com.thequiet.world.MazeLayout.R;

/**
 * Hand-placed parts of the plank dimension:
 * the sunny door (a trap over the void), the basement and bridge, the locked iron door,
 * the hidden lever, the red light hallway and the bedrock cages.
 */
public final class MazeStructures {
    private static final IBlockState PLANK = Blocks.PLANKS.getDefaultState();
    private static final IBlockState AIR = Blocks.AIR.getDefaultState();

    public static final BlockPos SPAWN = new BlockPos(0, FLOOR + 1, 0);

    // West side: door -> stairs -> basement -> door -> bridge over the void -> iron door.
    public static final int BRIDGE_Z = MazeLayout.WEST_EXIT_Z;
    private static final int BZ = BRIDGE_Z;
    public static final BlockPos BASEMENT_DOOR = new BlockPos(-R, FLOOR + 1, BZ);
    public static final BlockPos BRIDGE_DOOR = new BlockPos(-R - 22, 57, BZ);
    public static final BlockPos IRON_DOOR = new BlockPos(-R - 94, 57, BZ);
    /** Start of the bridge, right outside the basement. */
    public static final BlockPos STAR_SPAWN = new BlockPos(-R - 24, 57, BZ);
    /** Walking past this X (beyond the iron door) starts the red light game. */
    public static final double PAST_IRON_X = -R - 95;
    /** West end of the bridge platform. */
    public static final int PLATFORM_X0 = -R - 98;

    // East side: the sunny door.
    public static final BlockPos SUN_DOOR = new BlockPos(R, FLOOR + 1, MazeLayout.EAST_EXIT_Z);

    // Red light hallway.
    public static final int HALL_X0 = 10000;
    public static final int HALL_X1 = 10300;
    public static final int HALL_HALF_WIDTH = 7;
    public static final int HALL_CEIL = FLOOR + 25;

    // Cages.
    public static final int CAGE_X = 30000, CAGE_Y = 100, CAGE_Z = 30000;

    private MazeStructures() {}

    /** Where the lever is in this world. It moves with the world seed, so every new world hides it somewhere else. */
    public static BlockPos leverPos(long seed) {
        return MazeLayout.get(seed).leverPos;
    }

    private static void fill(World w, int x1, int y1, int z1, int x2, int y2, int z2, IBlockState s) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++)
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++)
                    w.setBlockState(new BlockPos(x, y, z), s, 2);
    }

    private static void door(World w, BlockPos lower, EnumFacing facing, net.minecraft.block.Block block) {
        w.setBlockState(lower, AIR, 2);
        w.setBlockState(lower.up(), AIR, 2);
        ItemDoor.placeDoor(w, lower, facing, block, false);
    }

    /** Builds the maze landmarks. Called once, the first time anyone enters. */
    public static void buildMaze(World w) {
        IBlockState fence = Blocks.OAK_FENCE.getDefaultState();

        // ---- Sunny door in the east wall. Opens onto blue sky and an endless drop. ----
        door(w, SUN_DOOR, EnumFacing.EAST, Blocks.OAK_DOOR);

        // ---- West structure: basement, bridge, iron door. ----
        // Solid shell beyond the west wall, then carve rooms out of it.
        fill(w, -R - 22, 55, BZ - 4, -R - 1, FLOOR + 5, BZ + 4, PLANK);
        // Landing behind the first door.
        fill(w, -R - 4, FLOOR + 1, BZ - 2, -R - 1, FLOOR + 4, BZ + 2, AIR);
        // Stairs down.
        IBlockState stair = Blocks.OAK_STAIRS.getDefaultState().withProperty(BlockStairs.FACING, EnumFacing.EAST);
        for (int i = 0; i <= 6; i++) {
            int x = -R - 5 - i, y = FLOOR - i;
            fill(w, x, y, BZ - 1, x, y, BZ + 1, stair);
            fill(w, x, y + 1, BZ - 1, x, FLOOR + 4, BZ + 1, AIR);
        }
        // Basement, lit by one lamp.
        fill(w, -R - 21, 57, BZ - 3, -R - 12, 61, BZ + 3, AIR);
        w.setBlockState(new BlockPos(-R - 16, 63, BZ), Blocks.REDSTONE_BLOCK.getDefaultState(), 2);
        w.setBlockState(new BlockPos(-R - 16, 62, BZ), Blocks.LIT_REDSTONE_LAMP.getDefaultState(), 2);
        door(w, BASEMENT_DOOR, EnumFacing.WEST, Blocks.OAK_DOOR);
        door(w, BRIDGE_DOOR, EnumFacing.WEST, Blocks.OAK_DOOR);

        // Bridge over the void with fence railings.
        fill(w, -R - 90, 56, BZ - 1, -R - 23, 56, BZ + 1, PLANK);
        fill(w, -R - 90, 57, BZ - 2, -R - 23, 57, BZ - 2, fence);
        fill(w, -R - 90, 57, BZ + 2, -R - 23, 57, BZ + 2, fence);
        fill(w, -R - 90, 56, BZ - 2, -R - 23, 56, BZ - 2, PLANK);
        fill(w, -R - 90, 56, BZ + 2, -R - 23, 56, BZ + 2, PLANK);

        // Platform with railings, and the wall holding the iron door.
        int px0 = PLATFORM_X0, px1 = -R - 91;
        fill(w, px0, 56, BZ - 4, px1, 56, BZ + 4, PLANK);
        fill(w, px0, 57, BZ - 4, px1, 57, BZ - 4, fence);
        fill(w, px0, 57, BZ + 4, px1, 57, BZ + 4, fence);
        fill(w, px0, 57, BZ - 4, px0, 57, BZ + 4, fence);
        fill(w, px1, 57, BZ - 4, px1, 57, BZ - 3, fence);
        fill(w, px1, 57, BZ + 3, px1, 57, BZ + 4, fence);
        fill(w, -R - 94, 57, BZ - 4, -R - 94, 61, BZ + 4, PLANK);
        door(w, IRON_DOOR, EnumFacing.WEST, Blocks.IRON_DOOR);
        // The lever itself is placed by the maze generator.
    }

    public static void openIronDoor(World w) {
        IBlockState s = w.getBlockState(IRON_DOOR);
        if (s.getBlock() instanceof BlockDoor) {
            ((BlockDoor) s.getBlock()).toggleDoor(w, IRON_DOOR, true);
        }
    }

    /** The 300-block hallway for red light, green light. */
    public static void buildHallway(World w) {
        int x0 = HALL_X0 - 1, x1 = HALL_X1 + 1, hw = HALL_HALF_WIDTH + 1;
        fill(w, x0, FLOOR, -hw, x1, FLOOR, hw, PLANK);
        fill(w, x0, HALL_CEIL, -hw, x1, HALL_CEIL, hw, PLANK);
        fill(w, x0, FLOOR + 1, -hw, x1, HALL_CEIL - 1, -hw, PLANK);
        fill(w, x0, FLOOR + 1, hw, x1, HALL_CEIL - 1, hw, PLANK);
        fill(w, x0, FLOOR + 1, -hw, x0, HALL_CEIL - 1, hw, PLANK);
        fill(w, x1, FLOOR + 1, -hw, x1, HALL_CEIL - 1, hw, PLANK);
        for (int x = HALL_X0; x <= HALL_X1; x += 8) {
            w.setBlockState(new BlockPos(x, HALL_CEIL, 0), Blocks.GLOWSTONE.getDefaultState(), 2);
            w.setBlockState(new BlockPos(x + 4, HALL_CEIL, -5), Blocks.GLOWSTONE.getDefaultState(), 2);
            w.setBlockState(new BlockPos(x + 4, HALL_CEIL, 5), Blocks.GLOWSTONE.getDefaultState(), 2);
        }
    }

    public static BlockPos cagePos(int index) {
        return new BlockPos(CAGE_X + index * 8, CAGE_Y, CAGE_Z);
    }

    /** A bedrock box with room for one player. */
    public static void buildCage(World w, int index) {
        BlockPos c = cagePos(index);
        fill(w, c.getX() - 1, c.getY() - 1, c.getZ() - 1, c.getX() + 1, c.getY() + 2, c.getZ() + 1,
                Blocks.BEDROCK.getDefaultState());
        w.setBlockState(c, AIR, 2);
        w.setBlockState(c.up(), AIR, 2);
    }
}
