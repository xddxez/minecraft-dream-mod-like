package com.thequiet.logic;

import com.thequiet.util.PlayerData;
import com.thequiet.util.Visibility;
import com.thequiet.world.MazeLayout;
import com.thequiet.world.QuietData;
import net.minecraft.block.BlockDoor;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static com.thequiet.world.MazeLayout.*;

/**
 * The living parts of the maze: walls that shift every 30 seconds, lights that black out
 * when "*" speeds up, rooms that lose power for good, and the path distances used by the
 * lever-finder-5000 and by "*" himself.
 */
public final class MazeRuntime {
    public static final int SHIFT_TICKS = 600;
    public static final int BLACKOUT_TICKS = 300;
    private static final int SHIFT_RANGE = 40;
    private static final int LAMP_RANGE_CELLS = 16;

    private static QuietData data;
    private static long blackoutUntil = -1;
    private static boolean blackout;
    private static int version;
    private static int[] leverDist;
    private static int leverDistVersion = -1;
    private static int[] exitDist;
    private static int exitDistVersion = -1;
    private static int cachedTarget = -1, cachedTargetVersion = -1;
    private static int[] cachedTargetDist;
    private static final Random RAND = new Random();

    private MazeRuntime() {}

    /** Forgets everything held in memory (the saved parts live in QuietData). */
    public static void reset() {
        data = null;
        blackoutUntil = -1;
        blackout = false;
        version++;
        leverDist = null;
        exitDist = null;
        cachedTargetDist = null;
        cachedTarget = -1;
    }

    private static QuietData data() {
        if (data == null) {
            World ow = DimensionManager.getWorld(0);
            if (ow != null) data = QuietData.get(ow);
        }
        return data;
    }

    // =====================================================================
    // lights
    // =====================================================================

    public static boolean isBlackout() {
        return blackout;
    }

    /** Whether a room's lamps should be on right now. */
    public static boolean lampWanted(MazeLayout layout, int room) {
        if (blackout || !layout.initiallyLit(room)) return false;
        QuietData d = data();
        return d == null || !d.lostRooms.contains(room);
    }

    /** Every light in the maze goes out for 15 seconds. */
    public static void startBlackout(WorldServer maze, long now) {
        blackoutUntil = Math.max(blackoutUntil, now + BLACKOUT_TICKS);
        if (!blackout) {
            blackout = true;
            syncLamps(maze);
        }
    }

    private static void endBlackout(WorldServer maze) {
        blackout = false;
        blackoutUntil = -1;
        loseRooms(maze, 2);
        syncLamps(maze);
    }

    /** A couple of lit rooms near the players never get their power back. */
    private static void loseRooms(WorldServer maze, int count) {
        QuietData d = data();
        if (d == null) return;
        MazeLayout layout = MazeLayout.get(maze.getSeed());
        List<Integer> candidates = new ArrayList<>();
        Set<Integer> seen = new HashSet<>();
        for (EntityPlayerMP p : mazePlayers(maze)) {
            int c = cellAt(p.posX, p.posZ);
            if (c < 0) continue;
            int pi = ci(c), pj = cj(c);
            for (int i = pi - 14; i <= pi + 14; i++) {
                for (int j = pj - 14; j <= pj + 14; j++) {
                    int r = layout.roomAtCell(i, j);
                    if (r < 0 || !seen.add(r)) continue;
                    if (r == layout.startRoom || !layout.initiallyLit(r) || d.lostRooms.contains(r)) continue;
                    if (layout.lamps(r).length == 0) continue;
                    candidates.add(r);
                }
            }
        }
        for (int k = 0; k < count && !candidates.isEmpty(); k++) {
            d.lostRooms.add(candidates.remove(RAND.nextInt(candidates.size())));
        }
        d.markDirty();
    }

    /** Turns lamps near the players on or off to match what they should be. */
    public static void syncLamps(WorldServer maze) {
        MazeLayout layout = MazeLayout.get(maze.getSeed());
        Set<Integer> rooms = new HashSet<>();
        for (EntityPlayer p : maze.playerEntities) {
            int c = cellAt(p.posX, p.posZ);
            if (c < 0) continue;
            int pi = ci(c), pj = cj(c);
            for (int i = pi - LAMP_RANGE_CELLS; i <= pi + LAMP_RANGE_CELLS; i++) {
                for (int j = pj - LAMP_RANGE_CELLS; j <= pj + LAMP_RANGE_CELLS; j++) {
                    int r = layout.roomAtCell(i, j);
                    if (r >= 0) rooms.add(r);
                }
            }
        }
        IBlockState power = Blocks.REDSTONE_BLOCK.getDefaultState();
        for (int r : rooms) {
            boolean on = lampWanted(layout, r);
            int[] lamps = layout.lamps(r);
            for (int k = 0; k < lamps.length; k += 3) {
                BlockPos lamp = world(lamps[k], lamps[k + 1], lamps[k + 2]);
                if (!maze.isBlockLoaded(lamp)) continue;
                BlockPos above = lamp.up();
                boolean powered = maze.getBlockState(above).getBlock() == Blocks.REDSTONE_BLOCK;
                if (powered != on) {
                    // The redstone block above the ceiling powers the lamp; the lamp follows by itself.
                    maze.setBlockState(above, on ? power : Blocks.AIR.getDefaultState(), 3);
                }
            }
        }
    }

    // =====================================================================
    // paths
    // =====================================================================

    private static boolean closed(int edge) {
        QuietData d = data();
        return d != null && d.closedEdges.contains(edge);
    }

    /** Can you walk through this edge right now? */
    public static boolean passable(MazeLayout layout, int edge) {
        byte t = layout.edgeType[edge];
        if (t == WALL) return false;
        return !closed(edge);
    }

    private static boolean walkable(MazeLayout layout, int cell) {
        return layout.roomOf[cell] >= 0 && !layout.pitCell[cell];
    }

    private static final int[][] STEPS = {{0, -1, NORTH}, {0, 1, SOUTH}, {-1, 0, WEST}, {1, 0, EAST}};

    /** Distances in cells from the given start cells, through open passages. -1 where unreachable. */
    public static int[] bfs(MazeLayout layout, int[] starts, Set<Integer> extraClosed) {
        int[] dist = new int[N * N];
        java.util.Arrays.fill(dist, -1);
        int[] queue = new int[N * N];
        int head = 0, tail = 0;
        for (int s : starts) {
            if (s >= 0 && dist[s] < 0 && walkable(layout, s)) {
                dist[s] = 0;
                queue[tail++] = s;
            }
        }
        while (head < tail) {
            int c = queue[head++];
            int i = ci(c), j = cj(c);
            for (int[] st : STEPS) {
                int ni = i + st[0], nj = j + st[1];
                if (!validCell(ni, nj)) continue;
                int n = cell(ni, nj);
                if (dist[n] >= 0 || !walkable(layout, n)) continue;
                int e = sideEdge(i, j, st[2]);
                if (!passable(layout, e) || (extraClosed != null && extraClosed.contains(e))) continue;
                dist[n] = dist[c] + 1;
                queue[tail++] = n;
            }
        }
        return dist;
    }

    private static int[] leverCells(MazeLayout layout) {
        int r = layout.leverRoom;
        List<Integer> cells = new ArrayList<>();
        for (int i = layout.x0(r); i <= layout.x1(r); i++)
            for (int j = layout.z0(r); j <= layout.z1(r); j++) cells.add(cell(i, j));
        int[] a = new int[cells.size()];
        for (int k = 0; k < a.length; k++) a[k] = cells.get(k);
        return a;
    }

    /** Path distance (cells) from every cell to the lever room. */
    public static int[] leverDistances(MazeLayout layout) {
        if (leverDist == null || leverDistVersion != version) {
            leverDist = bfs(layout, leverCells(layout), null);
            leverDistVersion = version;
        }
        return leverDist;
    }

    /** The cells of the west exit room (the basement door is in its west wall). */
    public static int[] exitCells() {
        int j = (WEST_EXIT_Z + R) / CELL;
        return new int[]{cell(0, j), cell(1, j)};
    }

    /** Path distance (cells) from every cell to the west exit. */
    public static int[] exitDistances(MazeLayout layout) {
        if (exitDist == null || exitDistVersion != version) {
            exitDist = bfs(layout, exitCells(), null);
            exitDistVersion = version;
        }
        return exitDist;
    }

    /** Walking distance in blocks from a spot to the maze exit door, or -1 if there is no way there. */
    public static int blocksToExit(MazeLayout layout, double x, double y, double z) {
        int c = cellAt(x, z);
        if (c < 0) return -1;
        int d = exitDistances(layout)[c];
        return d < 0 ? -1 : d * CELL + 2;
    }

    /** True while this player is running for the exit after the lever (they need a way to the exit, not the lever). */
    public static boolean escaping(EntityPlayer p) {
        NBTTagCompound d = PlayerData.get(p);
        return d.hasKey("escapeStart") && !d.getBoolean("escaped");
    }

    /** Distances from one target cell (where a player is), cached until the target or the walls change. */
    public static int[] distancesTo(MazeLayout layout, int targetCell) {
        if (cachedTargetDist == null || cachedTarget != targetCell || cachedTargetVersion != version) {
            cachedTargetDist = bfs(layout, new int[]{targetCell}, null);
            cachedTarget = targetCell;
            cachedTargetVersion = version;
        }
        return cachedTargetDist;
    }

    /** Walking distance in blocks from a spot to the lever, or -1 if there is no way there. */
    public static int blocksToLever(MazeLayout layout, double x, double y, double z) {
        int c = cellAt(x, z);
        if (c < 0) return -1;
        BlockPos lever = layout.leverPos;
        if (layout.roomOf[c] == layout.leverRoom) {
            double dx = lever.getX() + 0.5 - x, dz = lever.getZ() + 0.5 - z;
            return (int) Math.ceil(Math.sqrt(dx * dx + dz * dz));
        }
        int d = leverDistances(layout)[c];
        return d < 0 ? -1 : d * CELL + 2;
    }

    /** The cell `steps` cells further along the shortest way from `from` towards the target. */
    public static int stepToward(MazeLayout layout, int[] dist, int from, int steps) {
        int c = from;
        for (int k = 0; k < steps; k++) {
            if (c < 0 || dist[c] <= 0) break;
            int i = ci(c), j = cj(c), next = -1;
            for (int[] st : STEPS) {
                int ni = i + st[0], nj = j + st[1];
                if (!validCell(ni, nj)) continue;
                int n = cell(ni, nj);
                if (dist[n] >= 0 && dist[n] == dist[c] - 1 && passable(layout, sideEdge(i, j, st[2]))) {
                    next = n;
                    break;
                }
            }
            if (next < 0) break;
            c = next;
        }
        return c;
    }

    /** A random empty cell whose path distance from the target is within [min, max]; -1 if none. */
    public static int cellAtDistance(MazeLayout layout, int[] dist, int min, int max, Random rand) {
        List<Integer> picks = new ArrayList<>();
        for (int c = 0; c < dist.length; c++) {
            if (dist[c] < min || dist[c] > max) continue;
            int r = layout.roomOf[c];
            byte t = layout.type(r);
            if (t == T_PIT || t == T_STAIR || t == T_LEVER) continue;
            if (!layout.featuresAt(c).isEmpty()) continue;
            picks.add(c);
        }
        return picks.isEmpty() ? -1 : picks.get(rand.nextInt(picks.size()));
    }

    /** The middle of a cell's floor. */
    public static BlockPos cellCenter(int cell) {
        return world(ci(cell) * CELL + 2, FLOOR + 1, cj(cell) * CELL + 2);
    }

    // =====================================================================
    // hiding
    // =====================================================================

    /** In a hiding closet with its iron door shut. */
    public static boolean isHiding(EntityPlayer p) {
        MazeLayout layout = MazeLayout.get(p.world.getSeed());
        MazeLayout.Closet c = layout.closetAt(new BlockPos(p));
        if (c == null) return false;
        IBlockState door = p.world.getBlockState(c.door);
        return door.getBlock() == Blocks.IRON_DOOR && !BlockDoor.isOpen(p.world, c.door);
    }

    // =====================================================================
    // players
    // =====================================================================

    /** Players walking the maze right now (not caged, not in the cobblestone hallway). */
    public static List<EntityPlayerMP> mazePlayers(WorldServer maze) {
        List<EntityPlayerMP> out = new ArrayList<>();
        for (EntityPlayer ep : maze.playerEntities) {
            if (!(ep instanceof EntityPlayerMP) || ep.isDead) continue;
            NBTTagCompound d = PlayerData.get(ep);
            if (d.getBoolean("caged") || d.getBoolean("inHall")) continue;
            if (Math.abs(ep.posX) > R || Math.abs(ep.posZ) > R) continue;
            out.add((EntityPlayerMP) ep);
        }
        return out;
    }

    // =====================================================================
    // the loop
    // =====================================================================

    public static void tick(WorldServer maze, long now) {
        if (data() == null) return;
        if (blackout && now >= blackoutUntil) endBlackout(maze);
        if (maze.playerEntities.isEmpty()) return;
        if (now % SHIFT_TICKS == 0) shiftWalls(maze);
        if (now % 40 == 0) syncLamps(maze);
    }

    /** Hallways out of sight close up or open again, but there is always a way to the lever (or, after it, the exit). */
    public static void shiftWalls(WorldServer maze) {
        QuietData d = data();
        MazeLayout layout = MazeLayout.get(maze.getSeed());
        List<EntityPlayerMP> players = mazePlayers(maze);
        if (players.isEmpty()) return;

        Set<Integer> candidates = new HashSet<>();
        int rc = SHIFT_RANGE / CELL + 1;
        for (EntityPlayerMP p : players) {
            int c = cellAt(p.posX, p.posZ);
            if (c < 0) continue;
            int pi = ci(c), pj = cj(c);
            for (int i = pi - rc; i <= pi + rc + 1; i++) {
                for (int j = pj - rc; j <= pj + rc + 1; j++) {
                    if (i < 0 || j < 0 || i > N || j > N) continue;
                    if (j < N) {
                        int e = vEdge(i, j);
                        if (layout.shiftable[e]) candidates.add(e);
                    }
                    if (i < N) {
                        int e = hEdge(i, j);
                        if (layout.shiftable[e]) candidates.add(e);
                    }
                }
            }
        }
        List<Integer> list = new ArrayList<>(candidates);
        java.util.Collections.shuffle(list, RAND);

        int[] playerCells = new int[players.size()];
        boolean[] toExit = new boolean[players.size()];
        boolean anyLever = false, anyExit = false;
        for (int k = 0; k < players.size(); k++) {
            playerCells[k] = cellAt(players.get(k).posX, players.get(k).posZ);
            toExit[k] = escaping(players.get(k));
            if (toExit[k]) anyExit = true;
            else anyLever = true;
        }
        int[] lever = leverCells(layout);
        int[] exit = exitCells();
        int changes = 0;

        for (int e : list) {
            if (changes >= 24) break;
            if (RAND.nextFloat() >= 0.4F) continue;
            if (!safeToChange(maze, layout, e, players)) continue;
            boolean isClosed = d.closedEdges.contains(e);
            if (isClosed) {
                d.closedEdges.remove(e);
                setEdge(maze, layout, e, false);
                changes++;
            } else {
                Set<Integer> test = new HashSet<>();
                test.add(e);
                int[] distL = anyLever ? bfs(layout, lever, test) : null;
                int[] distE = anyExit ? bfs(layout, exit, test) : null;
                boolean ok = true;
                for (int k = 0; k < playerCells.length; k++) {
                    int pc = playerCells[k];
                    int[] dist = toExit[k] ? distE : distL;
                    if (pc >= 0 && walkable(layout, pc) && dist[pc] < 0) {
                        ok = false;
                        break;
                    }
                }
                if (!ok) continue;
                d.closedEdges.add(e);
                setEdge(maze, layout, e, true);
                changes++;
            }
            version++;
        }
        if (changes > 0) d.markDirty();
    }

    private static boolean safeToChange(WorldServer maze, MazeLayout layout, int e, List<EntityPlayerMP> players) {
        int[] mid = edgeBlock(e, 2);
        BlockPos center = world(mid[0], FLOOR + 2, mid[1]);
        if (!maze.isBlockLoaded(center)) return false;
        double cx = center.getX() + 0.5, cz = center.getZ() + 0.5;
        boolean near = false;
        for (EntityPlayerMP p : players) {
            double dx = p.posX - cx, dz = p.posZ - cz;
            if (dx * dx + dz * dz < SHIFT_RANGE * SHIFT_RANGE) near = true;
        }
        if (!near) return false;
        AxisAlignedBB box = new AxisAlignedBB(center).grow(3.5, 3, 3.5);
        if (!maze.getEntitiesWithinAABB(Entity.class, box).isEmpty()) return false;
        for (EntityPlayer p : maze.playerEntities) {
            for (int off = 1; off <= 4; off++) {
                int[] b = edgeBlock(e, off);
                if (Visibility.canSee(maze, p, world(b[0], FLOOR + 2, b[1]))) return false;
            }
        }
        return true;
    }

    /** Puts plank walls into a passage, or takes them out again. */
    private static void setEdge(WorldServer maze, MazeLayout layout, int e, boolean close) {
        IBlockState s = close ? Blocks.PLANKS.getDefaultState() : Blocks.AIR.getDefaultState();
        int[] cs = edgeCells(e);
        int top = Math.max(layout.ceilAtCell(ci(cs[0]), cj(cs[0])), layout.ceilAtCell(ci(cs[1]), cj(cs[1]))) - 1;
        if (layout.edgeType[e] == GAP) {
            int off = layout.edgeOff[e];
            for (int o = off; o <= off + 1; o++) {
                int[] b = edgeBlock(e, o);
                for (int y = FLOOR + 1; y <= FLOOR + 3; y++) maze.setBlockState(world(b[0], y, b[1]), s, 3);
            }
        } else {
            for (int o = 1; o <= 4; o++) {
                int[] b = edgeBlock(e, o);
                for (int y = FLOOR + 1; y <= top; y++) maze.setBlockState(world(b[0], y, b[1]), s, 3);
            }
        }
    }
}
