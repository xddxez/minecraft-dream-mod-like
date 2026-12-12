package com.thequiet.world;

import com.thequiet.logic.MazeRuntime;
import net.minecraft.block.Block;
import net.minecraft.block.BlockBed;
import net.minecraft.block.BlockButton;
import net.minecraft.block.BlockChest;
import net.minecraft.block.BlockFurnace;
import net.minecraft.block.BlockLever;
import net.minecraft.block.BlockPlanks;
import net.minecraft.block.BlockStairs;
import net.minecraft.block.BlockStandingSign;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.init.Biomes;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemDoor;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.tileentity.TileEntitySign;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkPrimer;
import net.minecraft.world.gen.IChunkGenerator;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static com.thequiet.world.MazeLayout.*;

/**
 * Builds the wooden maze from {@link MazeLayout}: floors, walls, doorways, ceilings and pits in the
 * chunk itself, then doors, lamps, closets and furniture when the chunk is populated.
 * Outside the maze there is only void, except the huge stone roots around the bridge.
 */
public class ChunkGeneratorPlank implements IChunkGenerator {
    /** Kept for older code: the maze's half width. */
    public static final int R = MazeLayout.R;
    public static final int FLOOR = MazeLayout.FLOOR;

    private static final IBlockState AIR = Blocks.AIR.getDefaultState();
    private static final IBlockState OAK = planks(BlockPlanks.EnumType.OAK);
    private static final IBlockState[] FLOORS = {
            OAK, planks(BlockPlanks.EnumType.SPRUCE), planks(BlockPlanks.EnumType.BIRCH), planks(BlockPlanks.EnumType.DARK_OAK)
    };
    private static final IBlockState LOG = Blocks.LOG.getDefaultState();
    private static final IBlockState FENCE = Blocks.OAK_FENCE.getDefaultState();
    private static final IBlockState STAIR = Blocks.OAK_STAIRS.getDefaultState().withProperty(BlockStairs.FACING, EnumFacing.EAST);

    private static final String[][] SIGNS = {
            {"", "turn back", "", ""},
            {"", "the lamps", "lie", ""},
            {"how long", "have you", "been here", ""},
            {"", "NO EXIT", "", ""},
            {"count the", "doors", "", ""},
            {"", "nothing", "is here", ""},
            {"it hears", "you", "", ""},
            {"left", "left", "left", ""},
            {"I saw", "the sun", "", "dont go"},
            {"", "dont open it", "", ""},
            {"why did", "you leave", "", ""},
            {"keep", "walking", "", ""},
            {"who put", "this here", "", ""},
            {"", "5 minutes", "", ""},
            {"", "", "behind", ""},
            {"this isnt", "the way", "", ""},
            {"the floor", "remembers", "", ""},
            {"", "find the", "lever", ""},
            {"I was", "here", "before", "you"},
            {"", "*", "", ""},
            {"the walls", "moved", "", ""},
            {"", "", "", "help"},
            {"hide", "", "", ""},
            {"stay in", "the light", "", ""},
            {"", "hello?", "", ""},
            {"you can", "not sleep", "here", ""},
            {"he opens", "doors", "now", ""},
            {"dont look", "down", "", ""},
    };

    private final World world;
    private final long seed;
    private final MazeLayout layout;
    private final BridgeScenery scenery;

    public ChunkGeneratorPlank(World world) {
        this.world = world;
        this.seed = world.getSeed();
        this.layout = MazeLayout.get(seed);
        this.scenery = BridgeScenery.get(seed);
    }

    private static IBlockState planks(BlockPlanks.EnumType t) {
        return Blocks.PLANKS.getDefaultState().withProperty(BlockPlanks.VARIANT, t);
    }

    public static int hash(int a, int b, int salt, long seed) {
        long h = seed ^ (a * 341873128712L) ^ (b * 132897987541L) ^ (salt * 0x9E3779B97F4A7C15L);
        h ^= h >>> 33;
        h *= 0xff51afd7ed558ccdL;
        h ^= h >>> 33;
        h *= 0xc4ceb9fe1a85ec53L;
        h ^= h >>> 33;
        return (int) (h & 0x7fffffffL);
    }

    public static boolean inside(int x, int z) {
        return Math.abs(x) <= R && Math.abs(z) <= R;
    }

    // =====================================================================
    // terrain
    // =====================================================================

    @Override
    public Chunk generateChunk(int chunkX, int chunkZ) {
        ChunkPrimer primer = new ChunkPrimer();
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int x = chunkX * 16 + lx, z = chunkZ * 16 + lz;
                if (inside(x, z)) column(primer, lx, lz, x + R, z + R);
            }
        }
        scenery.fill(primer, chunkX, chunkZ);
        Chunk chunk = new Chunk(world, primer, chunkX, chunkZ);
        byte[] biomes = chunk.getBiomeArray();
        byte voidId = (byte) Biome.getIdForBiome(Biomes.VOID);
        for (int i = 0; i < biomes.length; i++) biomes[i] = voidId;
        chunk.generateSkylightMap();
        return chunk;
    }

    private static void fillY(ChunkPrimer p, int lx, int lz, int y0, int y1, IBlockState s) {
        for (int y = y0; y <= y1; y++) p.setBlockState(lx, y, lz, s);
    }

    private void floor(ChunkPrimer p, int lx, int lz, IBlockState top) {
        p.setBlockState(lx, FLOOR - 1, lz, OAK);
        p.setBlockState(lx, FLOOR, lz, top);
    }

    /** One column of the maze; xp, zp are 0..1000. */
    private void column(ChunkPrimer p, int lx, int lz, int xp, int zp) {
        int i = xp / CELL, j = zp / CELL;
        boolean onV = xp % CELL == 0, onH = zp % CELL == 0;
        int ax = xp % CELL, az = zp % CELL;

        if (onV && onH) {
            post(p, lx, lz, i, j);
        } else if (onV) {
            edgeColumn(p, lx, lz, vEdge(i, j), az, i - 1, j, i, j, xp, zp);
        } else if (onH) {
            edgeColumn(p, lx, lz, hEdge(i, j), ax, i, j - 1, i, j, xp, zp);
        } else {
            interior(p, lx, lz, layout.roomOf[cell(i, j)], i, j, xp, zp);
        }
    }

    private int ceilOr(int i, int j, int fallback) {
        return validCell(i, j) ? layout.ceilAtCell(i, j) : fallback;
    }

    private void post(ChunkPrimer p, int lx, int lz, int i, int j) {
        int top = FLOOR + 5;
        int room = -2;
        boolean same = true, allPit = true;
        int[][] around = {{i - 1, j - 1}, {i, j - 1}, {i - 1, j}, {i, j}};
        for (int[] c : around) {
            if (!validCell(c[0], c[1])) {
                same = false;
                allPit = false;
                continue;
            }
            top = Math.max(top, layout.ceilAtCell(c[0], c[1]));
            int r = layout.roomAtCell(c[0], c[1]);
            if (room == -2) room = r;
            else if (room != r) same = false;
            if (!layout.pitCell[cell(c[0], c[1])]) allPit = false;
        }
        if (same && room >= 0) {
            // A post in the middle of a room: gone, unless the room has pillars.
            boolean pillar = layout.type(room) == T_BIG && layout.pillars(room)
                    && (i - layout.x0(room)) % 3 == 0 && (j - layout.z0(room)) % 3 == 0;
            if (allPit) return;
            if (pillar) {
                floor(p, lx, lz, FLOORS[layout.floorVariant(room)]);
                fillY(p, lx, lz, FLOOR + 1, top, LOG);
                return;
            }
            interior(p, lx, lz, room, Math.min(i, N - 1), Math.min(j, N - 1), i * CELL, j * CELL);
            return;
        }
        floor(p, lx, lz, OAK);
        fillY(p, lx, lz, FLOOR + 1, top - 1, LOG);
        p.setBlockState(lx, top, lz, OAK);
    }

    private void edgeColumn(ChunkPrimer p, int lx, int lz, int edge, int off, int ai, int aj, int bi, int bj, int xp, int zp) {
        boolean aOk = validCell(ai, aj), bOk = validCell(bi, bj);
        int top = Math.max(ceilOr(ai, aj, FLOOR + 5), ceilOr(bi, bj, FLOOR + 5));
        byte t = aOk && bOk ? layout.edgeType[edge] : WALL;
        if (t == OPEN) {
            int room = layout.roomAtCell(bi, bj);
            if (layout.pitCell[cell(ai, aj)] && layout.pitCell[cell(bi, bj)]) return; // inside a pit
            interior(p, lx, lz, room, bi, bj, xp, zp);
            return;
        }
        floor(p, lx, lz, OAK);
        int eo = layout.edgeOff[edge];
        int open = 0;
        if (t == DOOR && off == eo) open = 2;
        if (t == GAP && (off == eo || off == eo + 1)) open = 3;
        fillY(p, lx, lz, FLOOR + 1 + open, top, OAK);
    }

    private void interior(ChunkPrimer p, int lx, int lz, int room, int i, int j, int xp, int zp) {
        if (room < 0) return;
        byte t = layout.type(room);
        int ceil = layout.ceil(room);
        IBlockState fl = FLOORS[layout.floorVariant(room)];

        boolean hole = layout.pitCell[cell(i, j)];
        if (t == T_PIT) {
            int bx0 = layout.x0(room) * CELL + 1, bx1 = layout.x1(room) * CELL + 4;
            int bz0 = layout.z0(room) * CELL + 1, bz1 = layout.z1(room) * CELL + 4;
            hole = xp > bx0 && xp < bx1 && zp > bz0 && zp < bz1;
        }
        if (!hole) floor(p, lx, lz, fl);

        if (t == T_STAIR) {
            stairColumn(p, lx, lz, room, xp, zp);
            return;
        }
        p.setBlockState(lx, ceil, lz, OAK);
    }

    /** The stairwell room: stairs up along the north side, a fake second floor above. */
    private void stairColumn(ChunkPrimer p, int lx, int lz, int room, int xp, int zp) {
        int a = xp - layout.x0(room) * CELL, b = zp - layout.z0(room) * CELL;
        boolean well = b >= 1 && b <= 3;
        if (well && a >= 2 && a <= 6) {
            int k = a - 2;
            if (k > 0) fillY(p, lx, lz, FLOOR + 1, FLOOR + k, OAK);
            p.setBlockState(lx, FLOOR + 1 + k, lz, STAIR);
        }
        boolean holeAbove = well && (a == 4 || a == 5);
        boolean stairTop = well && a == 6;
        if (!holeAbove && !stairTop) p.setBlockState(lx, FLOOR + 5, lz, OAK);
        if ((a == 3 && well) || (b == 4 && a >= 3 && a <= 5)) p.setBlockState(lx, FLOOR + 6, lz, FENCE);
        p.setBlockState(lx, FLOOR + 11, lz, OAK);
    }

    // =====================================================================
    // populating: doors, lamps, furniture
    // =====================================================================

    /** Places a block only if it lies in the chunk being populated (no cascading chunk loads). */
    private final class Placer {
        final int x0, z0;

        Placer(int chunkX, int chunkZ) {
            x0 = chunkX * 16;
            z0 = chunkZ * 16;
        }

        boolean in(BlockPos pos) {
            return pos.getX() >= x0 && pos.getX() < x0 + 16 && pos.getZ() >= z0 && pos.getZ() < z0 + 16;
        }

        void put(BlockPos pos, IBlockState s) {
            if (in(pos)) world.setBlockState(pos, s, 2);
        }
    }

    @Override
    public void populate(int chunkX, int chunkZ) {
        Placer pl = new Placer(chunkX, chunkZ);
        int xp0 = chunkX * 16 + R, zp0 = chunkZ * 16 + R;
        if (xp0 + 15 < 0 || zp0 + 15 < 0 || xp0 > 2 * R || zp0 > 2 * R) return;
        int i0 = Math.max(0, Math.floorDiv(xp0, CELL)), i1 = Math.min(N - 1, Math.floorDiv(xp0 + 15, CELL));
        int j0 = Math.max(0, Math.floorDiv(zp0, CELL)), j1 = Math.min(N - 1, Math.floorDiv(zp0 + 15, CELL));
        Set<Integer> rooms = new HashSet<>();
        for (int i = i0; i <= i1; i++) {
            for (int j = j0; j <= j1; j++) {
                rooms.add(layout.roomOf[cell(i, j)]);
                doorOn(pl, vEdge(i, j));
                doorOn(pl, hEdge(i, j));
                for (Feature f : layout.featuresAt(cell(i, j))) feature(pl, f);
            }
        }
        for (int room : rooms) {
            if (room < 0) continue;
            int[] lamps = layout.lamps(room);
            boolean on = MazeRuntime.lampWanted(layout, room);
            for (int k = 0; k < lamps.length; k += 3) {
                BlockPos lamp = world(lamps[k], lamps[k + 1], lamps[k + 2]);
                if (!pl.in(lamp)) continue;
                world.setBlockState(lamp.up(), on ? Blocks.REDSTONE_BLOCK.getDefaultState() : AIR, 2);
                world.setBlockState(lamp, on ? Blocks.LIT_REDSTONE_LAMP.getDefaultState() : Blocks.REDSTONE_LAMP.getDefaultState(), 2);
            }
        }
        if (pl.in(layout.leverPos)) {
            world.setBlockState(layout.leverPos, Blocks.LEVER.getDefaultState()
                    .withProperty(BlockLever.FACING, BlockLever.EnumOrientation.UP_X), 2);
        }
    }

    private void doorOn(Placer pl, int edge) {
        if (layout.edgeType[edge] != DOOR) return;
        int[] b = edgeBlock(edge, layout.edgeOff[edge]);
        BlockPos pos = world(b[0], FLOOR + 1, b[1]);
        if (!pl.in(pos)) return;
        int h = hash(b[0], b[1], 21, seed);
        Block door = h % 10 < 7 ? Blocks.OAK_DOOR : h % 10 < 9 ? Blocks.SPRUCE_DOOR : Blocks.BIRCH_DOOR;
        EnumFacing facing = isVertical(edge) ? ((h >> 4) % 2 == 0 ? EnumFacing.EAST : EnumFacing.WEST)
                : ((h >> 4) % 2 == 0 ? EnumFacing.SOUTH : EnumFacing.NORTH);
        ItemDoor.placeDoor(world, pos, facing, door, (h >> 6) % 2 == 0);
    }

    private static EnumFacing outOf(int side) {
        switch (side) {
            case NORTH: return EnumFacing.SOUTH;
            case SOUTH: return EnumFacing.NORTH;
            case WEST: return EnumFacing.EAST;
            default: return EnumFacing.WEST;
        }
    }

    private static EnumFacing alongU(int side) {
        switch (side) {
            case NORTH: return EnumFacing.EAST;
            case SOUTH: return EnumFacing.WEST;
            case WEST: return EnumFacing.NORTH;
            default: return EnumFacing.SOUTH;
        }
    }

    private BlockPos at(Feature f, int u, int v, int dy) {
        int i = ci(f.cell), j = cj(f.cell);
        return world(frameX(i, f.side, u, v), f.baseY + dy, frameZ(j, f.side, u, v));
    }

    private void feature(Placer pl, Feature f) {
        EnumFacing out = outOf(f.side);
        switch (f.kind) {
            case F_FURNACE:
                pl.put(at(f, f.u, 1, 0), Blocks.FURNACE.getDefaultState().withProperty(BlockFurnace.FACING, out));
                break;
            case F_CHEST:
            case F_NOTEBOOK: {
                BlockPos pos = at(f, f.u, 1, 0);
                if (!pl.in(pos)) break;
                world.setBlockState(pos, Blocks.CHEST.getDefaultState().withProperty(BlockChest.FACING, out), 2);
                TileEntity te = world.getTileEntity(pos);
                if (te instanceof TileEntityChest) {
                    Random r = new Random(f.data);
                    if (f.kind == F_NOTEBOOK) Notebooks.fillWithNotebook((TileEntityChest) te, r);
                    else Notebooks.fillWithJunk((TileEntityChest) te, r);
                }
                break;
            }
            case F_BED: {
                EnumFacing along = alongU(f.side);
                IBlockState bed = Blocks.BED.getDefaultState().withProperty(BlockBed.FACING, along)
                        .withProperty(BlockBed.OCCUPIED, false);
                pl.put(at(f, f.u, 1, 0), bed.withProperty(BlockBed.PART, BlockBed.EnumPartType.FOOT));
                pl.put(at(f, f.u + 1, 1, 0), bed.withProperty(BlockBed.PART, BlockBed.EnumPartType.HEAD));
                break;
            }
            case F_SIGN: {
                BlockPos pos = at(f, f.u, 3, 0);
                if (!pl.in(pos)) break;
                int h = f.data;
                world.setBlockState(pos, Blocks.STANDING_SIGN.getDefaultState()
                        .withProperty(BlockStandingSign.ROTATION, h & 15), 2);
                TileEntity te = world.getTileEntity(pos);
                if (te instanceof TileEntitySign) {
                    String[] lines = SIGNS[(h >>> 5) % SIGNS.length];
                    for (int k = 0; k < 4; k++) {
                        ((TileEntitySign) te).signText[k] = new TextComponentString(lines[k]);
                    }
                }
                break;
            }
            case F_CLOSET:
                closet(pl, f);
                break;
            default:
                break;
        }
    }

    /** Hiding closet: plank box, iron door, a stone button inside and one outside. */
    private void closet(Placer pl, Feature f) {
        int u = f.u;
        for (int dy = 0; dy <= 2; dy++) {
            pl.put(at(f, u - 1, 1, dy), OAK);
            pl.put(at(f, u + 1, 1, dy), OAK);
            pl.put(at(f, u - 1, 2, dy), OAK);
            pl.put(at(f, u + 1, 2, dy), OAK);
        }
        pl.put(at(f, u, 1, 0), AIR);
        pl.put(at(f, u, 1, 1), AIR);
        pl.put(at(f, u, 1, 2), OAK);
        pl.put(at(f, u, 2, 2), OAK);
        BlockPos door = at(f, u, 2, 0);
        if (pl.in(door)) {
            world.setBlockState(door, AIR, 2);
            world.setBlockState(door.up(), AIR, 2);
            ItemDoor.placeDoor(world, door, outOf(f.side).getOpposite(), Blocks.IRON_DOOR, (f.data & 1) == 0);
        }
        // Inside: on the side wall, next to the door's top half.
        pl.put(at(f, u, 1, 1), Blocks.STONE_BUTTON.getDefaultState().withProperty(BlockButton.FACING, alongU(f.side)));
        // Outside: on the front beside the door; it powers the plank it sits on, which touches the door.
        pl.put(at(f, u + 1, 3, 1), Blocks.STONE_BUTTON.getDefaultState().withProperty(BlockButton.FACING, outOf(f.side)));
    }

    // =====================================================================

    @Override
    public boolean generateStructures(Chunk chunkIn, int x, int z) {
        return false;
    }

    @Override
    public List<Biome.SpawnListEntry> getPossibleCreatures(EnumCreatureType creatureType, BlockPos pos) {
        return Collections.emptyList();
    }

    @Nullable
    @Override
    public BlockPos getNearestStructurePos(World worldIn, String structureName, BlockPos position, boolean findUnexplored) {
        return null;
    }

    @Override
    public void recreateStructures(Chunk chunkIn, int x, int z) {
    }

    @Override
    public boolean isInsideStructure(World worldIn, String structureName, BlockPos pos) {
        return false;
    }
}
