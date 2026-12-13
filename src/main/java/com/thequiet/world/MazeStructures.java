package com.thequiet.world;

import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockLever;
import net.minecraft.block.BlockPlanks;
import net.minecraft.block.BlockTorch;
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
 * the cobblestone hallway past the iron door, and the bedrock cages.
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
    /** Walking past this X (through the iron door) puts you in the cobblestone hallway. */
    public static final double PAST_IRON_X = -R - 94.7;
    /** West end of the bridge platform (the iron door wall is just past it). */
    public static final int PLATFORM_X0 = -R - 93;

    // East side: the sunny door.
    public static final BlockPos SUN_DOOR = new BlockPos(R, FLOOR + 1, MazeLayout.EAST_EXIT_Z);

    // The cobblestone hallway behind the iron door: 5 wide, 4 tall, running west.
    /** X of the iron door wall (the east end of the hallway). */
    public static final int HALL_EAST_WALL = -R - 94;
    /** X of the spruce wall holding the dark oak door at the far end. */
    public static final int HALL_DOOR_X = -R - 150;
    /** The hallway floor block; you walk at HALL_FLOOR + 1. */
    public static final int HALL_FLOOR = 56;
    /** Half the hallway's width (5 wide: BZ-2..BZ+2). */
    public static final int HALL_HALF = 2;
    /** Torches are this far apart, and the endless loop moves you back by the same amount, so it is seamless. */
    public static final int HALL_LOOP = 4;
    /** Facing the door, you can never get further in than this (plus one loop). */
    public static final double HALL_ANCHOR = -R - 99;
    public static final BlockPos HALL_DOOR = new BlockPos(HALL_DOOR_X, HALL_FLOOR + 1, BRIDGE_Z);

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
        fill(w, px1, 57, BZ - 4, px1, 57, BZ - 3, fence);
        fill(w, px1, 57, BZ + 3, px1, 57, BZ + 4, fence);

        buildCobbleHallway(w);
        door(w, IRON_DOOR, EnumFacing.WEST, Blocks.IRON_DOOR);
        // The lever itself is placed by the maze generator.
    }

    /**
     * The hallway past the iron door: cobblestone, 5 wide and 4 tall, torches every 4 blocks,
     * a dark oak door in a spruce wall at the far end. The endless part is done by HallwayEscape.
     */
    private static void buildCobbleHallway(World w) {
        IBlockState cobble = Blocks.COBBLESTONE.getDefaultState();
        int x0 = HALL_DOOR_X, x1 = HALL_EAST_WALL;
        int y0 = HALL_FLOOR, y1 = HALL_FLOOR + 5;
        int z0 = BZ - HALL_HALF - 1, z1 = BZ + HALL_HALF + 1;
        // Solid box, then hollow it out.
        fill(w, x0, y0, z0, x1, y1, z1, cobble);
        fill(w, x0 + 1, y0 + 1, z0 + 1, x1 - 1, y1 - 1, z1 - 1, AIR);
        // Wider plank wall around the iron door, as seen from the bridge.
        fill(w, x1, y0 + 1, BZ - 4, x1, y1, BZ - HALL_HALF - 2, PLANK);
        fill(w, x1, y0 + 1, BZ + HALL_HALF + 2, x1, y1, BZ + 4, PLANK);
        // Torches on both walls, all the same distance apart.
        IBlockState north = Blocks.TORCH.getDefaultState().withProperty(BlockTorch.FACING, EnumFacing.SOUTH);
        IBlockState south = Blocks.TORCH.getDefaultState().withProperty(BlockTorch.FACING, EnumFacing.NORTH);
        for (int x = x1 - 2; x > x0; x -= HALL_LOOP) {
            w.setBlockState(new BlockPos(x, y0 + 3, z0 + 1), north, 2);
            w.setBlockState(new BlockPos(x, y0 + 3, z1 - 1), south, 2);
        }
        // The far end: spruce planks with a dark oak door.
        IBlockState spruce = Blocks.PLANKS.getDefaultState().withProperty(BlockPlanks.VARIANT, BlockPlanks.EnumType.SPRUCE);
        fill(w, x0, y0 + 1, z0 + 1, x0, y1 - 1, z1 - 1, spruce);
        door(w, HALL_DOOR, EnumFacing.EAST, Blocks.DARK_OAK_DOOR);
    }

    /** Whether a spot is inside the cobblestone hallway (between the iron door and the far door). */
    public static boolean inHallway(double x, double y, double z) {
        return x < PAST_IRON_X && x > HALL_DOOR_X && y > HALL_FLOOR - 1 && y < HALL_FLOOR + 6
                && Math.abs(z - (BRIDGE_Z + 0.5)) < HALL_HALF + 1.5;
    }

    /** Puts the lever back up and shuts the iron door, for a fresh run through the maze. */
    public static void resetLever(World w) {
        BlockPos pos = leverPos(w.getSeed());
        IBlockState s = w.getBlockState(pos);
        if (s.getBlock() instanceof BlockLever && s.getValue(BlockLever.POWERED)) {
            w.setBlockState(pos, s.withProperty(BlockLever.POWERED, false), 3);
        }
        IBlockState d = w.getBlockState(IRON_DOOR);
        if (d.getBlock() instanceof BlockDoor && BlockDoor.isOpen(w, IRON_DOOR)) {
            ((BlockDoor) d.getBlock()).toggleDoor(w, IRON_DOOR, false);
        }
    }

    public static void openIronDoor(World w) {
        IBlockState s = w.getBlockState(IRON_DOOR);
        if (s.getBlock() instanceof BlockDoor) {
            ((BlockDoor) s.getBlock()).toggleDoor(w, IRON_DOOR, true);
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
