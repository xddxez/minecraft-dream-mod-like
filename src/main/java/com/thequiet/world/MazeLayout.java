package com.thequiet.world;

import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * The plan of the whole plank maze, worked out once from the world seed.
 *
 * The maze is a grid of 40 x 40 cells, 5 blocks each, from -100 to 100 on X and Z
 * (small enough to beat in about 10 minutes).
 * Grid lines (every 5th block) hold walls, doors and doorways; the 4x4 inside of a cell is floor.
 * Cells are grouped into rooms: small rooms, hallways (some lined with doors), huge empty rooms,
 * pit rooms, stairwells to a fake second floor full of closets, the start room and the lever room.
 *
 * Coordinates called "x'" / "z'" below are block coordinates shifted by R, so they run 0..2R.
 * Nothing here touches the world: the chunk generator and the runtime read from it.
 */
public final class MazeLayout {
    public static final int R = 100;
    public static final int CELL = 5;
    public static final int N = 2 * R / CELL;
    /** How much smaller this maze is than a 200x200-cell one; room counts scale with it. */
    private static final double AREA = N * N / 40000.0;
    public static final int FLOOR = 63;

    // ---- edge kinds ----
    public static final byte WALL = 0, OPEN = 1, DOOR = 2, GAP = 3;

    // ---- room kinds ----
    public static final byte T_ROOM = 0, T_HALL = 1, T_SIDE = 2, T_BIG = 3, T_PIT = 4,
            T_STAIR = 5, T_LEVER = 6, T_START = 7, T_EXIT = 8;

    // ---- sides of a cell ----
    public static final int NORTH = 0, SOUTH = 1, WEST = 2, EAST = 3;

    // ---- feature kinds ----
    public static final byte F_FURNACE = 0, F_CHEST = 1, F_NOTEBOOK = 2, F_BED = 3, F_CLOSET = 4, F_SIGN = 5;

    /** Z of the west exit (basement door, bridge, iron door). */
    public static final int WEST_EXIT_Z = -18;
    /** Z of the sunny door on the east wall. */
    public static final int EAST_EXIT_Z = 22;

    public static final int V_EDGES = (N + 1) * N;
    public static final int EDGES = 2 * (N + 1) * N;

    /** Something placed against a wall of one cell. */
    public static final class Feature {
        public final byte kind;
        public final int cell;
        public final int side;
        /** Position along the wall (1..4) of the feature's anchor block. */
        public final int u;
        public final int baseY;
        public final int data;

        Feature(byte kind, int cell, int side, int u, int baseY, int data) {
            this.kind = kind;
            this.cell = cell;
            this.side = side;
            this.u = u;
            this.baseY = baseY;
            this.data = data;
        }
    }

    /** A hiding closet: 1x1 inside, iron door, stone button inside and out. */
    public static final class Closet {
        public final BlockPos inside;
        public final BlockPos door;

        Closet(BlockPos inside, BlockPos door) {
            this.inside = inside;
            this.door = door;
        }
    }

    public final long seed;
    public final int[] roomOf = new int[N * N];
    public final byte[] edgeType = new byte[EDGES];
    public final byte[] edgeOff = new byte[EDGES];
    public final boolean[] shiftable = new boolean[EDGES];
    public final boolean[] pitCell = new boolean[N * N];

    // rooms
    private int roomCount;
    private byte[] rType = new byte[1024];
    private int[] rx0 = new int[1024], rz0 = new int[1024], rx1 = new int[1024], rz1 = new int[1024];
    private int[] rCeil = new int[1024];
    private boolean[] rLit = new boolean[1024];
    private byte[] rFloor = new byte[1024];
    private boolean[] rPillars = new boolean[1024];
    private int[][] lampCache;

    private final Map<Integer, List<Feature>> features = new HashMap<>();
    private final Map<Long, Closet> closets = new HashMap<>();
    private final List<Closet> closetList = new ArrayList<>();

    public BlockPos leverPos;
    public int leverRoom = -1;
    public int startRoom = -1;

    private static final Map<Long, MazeLayout> CACHE = new HashMap<>();

    public static synchronized MazeLayout get(long seed) {
        MazeLayout l = CACHE.get(seed);
        if (l == null) {
            l = new MazeLayout(seed);
            CACHE.clear();
            CACHE.put(seed, l);
        }
        return l;
    }

    // =====================================================================
    // index helpers
    // =====================================================================

    public static int cell(int i, int j) {
        return i * N + j;
    }

    public static int ci(int cell) {
        return cell / N;
    }

    public static int cj(int cell) {
        return cell % N;
    }

    public static boolean validCell(int i, int j) {
        return i >= 0 && j >= 0 && i < N && j < N;
    }

    /** Vertical edge on grid line x' = 5i, between cell (i-1, j) and (i, j). */
    public static int vEdge(int i, int j) {
        return i * N + j;
    }

    /** Horizontal edge on grid line z' = 5j, between cell (i, j-1) and (i, j). */
    public static int hEdge(int i, int j) {
        return V_EDGES + i * (N + 1) + j;
    }

    public static boolean isVertical(int edge) {
        return edge < V_EDGES;
    }

    /** Edge on one side of a cell. */
    public static int sideEdge(int i, int j, int side) {
        switch (side) {
            case NORTH: return hEdge(i, j);
            case SOUTH: return hEdge(i, j + 1);
            case WEST: return vEdge(i, j);
            default: return vEdge(i + 1, j);
        }
    }

    /** The two cells an edge separates; -1 where the edge is the outer wall. */
    public static int[] edgeCells(int edge) {
        if (edge < V_EDGES) {
            int i = edge / N, j = edge % N;
            return new int[]{i > 0 ? cell(i - 1, j) : -1, i < N ? cell(i, j) : -1};
        }
        int e = edge - V_EDGES;
        int i = e / (N + 1), j = e % (N + 1);
        return new int[]{j > 0 ? cell(i, j - 1) : -1, j < N ? cell(i, j) : -1};
    }

    /** x', z' of the block at the given offset (1..4) along an edge. */
    public static int[] edgeBlock(int edge, int off) {
        if (edge < V_EDGES) {
            int i = edge / N, j = edge % N;
            return new int[]{i * CELL, j * CELL + off};
        }
        int e = edge - V_EDGES;
        int i = e / (N + 1), j = e % (N + 1);
        return new int[]{i * CELL + off, j * CELL};
    }

    public static BlockPos world(int xp, int y, int zp) {
        return new BlockPos(xp - R, y, zp - R);
    }

    /** Cell under a world position, or -1 outside the maze. */
    public static int cellAt(double x, double z) {
        int xp = (int) Math.floor(x) + R, zp = (int) Math.floor(z) + R;
        if (xp < 0 || zp < 0 || xp >= N * CELL || zp >= N * CELL) return -1;
        return cell(xp / CELL, zp / CELL);
    }

    // ---- local frame: u runs along a wall, v away from it into the cell (both 1..4) ----

    public static int frameX(int i, int side, int u, int v) {
        switch (side) {
            case NORTH: return i * CELL + u;
            case SOUTH: return i * CELL + CELL - u;
            case WEST: return i * CELL + v;
            default: return i * CELL + CELL - v;
        }
    }

    public static int frameZ(int j, int side, int u, int v) {
        switch (side) {
            case NORTH: return j * CELL + v;
            case SOUTH: return j * CELL + CELL - v;
            case WEST: return j * CELL + CELL - u;
            default: return j * CELL + u;
        }
    }

    // =====================================================================
    // room queries
    // =====================================================================

    public int roomCount() {
        return roomCount;
    }

    public byte type(int room) {
        return rType[room];
    }

    public int ceil(int room) {
        return rCeil[room];
    }

    public boolean initiallyLit(int room) {
        return rLit[room];
    }

    public int floorVariant(int room) {
        return rFloor[room];
    }

    public boolean pillars(int room) {
        return rPillars[room];
    }

    public int x0(int room) { return rx0[room]; }
    public int z0(int room) { return rz0[room]; }
    public int x1(int room) { return rx1[room]; }
    public int z1(int room) { return rz1[room]; }

    public int roomAtCell(int i, int j) {
        return validCell(i, j) ? roomOf[cell(i, j)] : -1;
    }

    public int ceilAtCell(int i, int j) {
        int r = roomAtCell(i, j);
        return r < 0 ? FLOOR + 5 : rCeil[r];
    }

    public List<Feature> featuresAt(int cell) {
        List<Feature> l = features.get(cell);
        return l == null ? Collections.<Feature>emptyList() : l;
    }

    public Closet closetAt(BlockPos pos) {
        return closets.get(pos.toLong());
    }

    public List<Closet> closets() {
        return closetList;
    }

    /** Lamp positions of a room as {x', y, z'} triples (y is the ceiling block). */
    public int[] lamps(int room) {
        if (lampCache[room] == null) lampCache[room] = computeLamps(room);
        return lampCache[room];
    }

    private int[] computeLamps(int room) {
        List<int[]> out = new ArrayList<>();
        byte t = rType[room];
        int x0 = rx0[room], z0 = rz0[room], x1 = rx1[room], z1 = rz1[room];
        int w = x1 - x0 + 1, h = z1 - z0 + 1;
        int y = rCeil[room];
        if (t == T_STAIR) {
            out.add(new int[]{x0 * CELL + 4, FLOOR + 11, (z0 + 1) * CELL + 2});
            out.add(new int[]{(x0 + 2) * CELL + 2, FLOOR + 11, (z0 + 1) * CELL + 2});
        } else if (t == T_BIG) {
            for (int i = x0; i <= x1; i++)
                for (int j = z0; j <= z1; j++)
                    if ((i - x0) % 3 == 1 && (j - z0) % 3 == 1 && !pitCell[cell(i, j)])
                        out.add(new int[]{i * CELL + 2, y, j * CELL + 2});
        } else if (t == T_HALL) {
            for (int i = x0; i <= x1; i++)
                for (int j = z0; j <= z1; j++)
                    if (((i - x0) + (j - z0)) % 2 == 0) out.add(new int[]{i * CELL + 2, y, j * CELL + 2});
        } else if (w * h <= 4) {
            int bx0 = x0 * CELL + 1, bx1 = x1 * CELL + 4, bz0 = z0 * CELL + 1, bz1 = z1 * CELL + 4;
            out.add(new int[]{(bx0 + bx1) / 2, y, (bz0 + bz1) / 2});
        } else {
            for (int i = x0; i <= x1; i++)
                for (int j = z0; j <= z1; j++)
                    if ((i - x0) % 2 == 0 && (j - z0) % 2 == 0) out.add(new int[]{i * CELL + 2, y, j * CELL + 2});
        }
        int[] a = new int[out.size() * 3];
        for (int k = 0; k < out.size(); k++) {
            a[k * 3] = out.get(k)[0];
            a[k * 3 + 1] = out.get(k)[1];
            a[k * 3 + 2] = out.get(k)[2];
        }
        return a;
    }

    // =====================================================================
    // generation
    // =====================================================================

    private MazeLayout(long seed) {
        this.seed = seed;
        Random rnd = new Random(seed * 0x5DEECE66DL + 0x51A7E5L);
        Arrays.fill(roomOf, -1);
        placeSpecialRooms(rnd);
        placeHalls(rnd);
        fillRooms(rnd);
        openRoomInsides();
        connect(rnd);
        placeLever(rnd);
        placeFeatures();
        lampCache = new int[roomCount][];
    }

    private int newRoom(byte type, int x0, int z0, int x1, int z1, int ceil, boolean lit) {
        if (roomCount == rType.length) {
            int n = rType.length * 2;
            rType = Arrays.copyOf(rType, n);
            rx0 = Arrays.copyOf(rx0, n);
            rz0 = Arrays.copyOf(rz0, n);
            rx1 = Arrays.copyOf(rx1, n);
            rz1 = Arrays.copyOf(rz1, n);
            rCeil = Arrays.copyOf(rCeil, n);
            rLit = Arrays.copyOf(rLit, n);
            rFloor = Arrays.copyOf(rFloor, n);
            rPillars = Arrays.copyOf(rPillars, n);
        }
        int id = roomCount++;
        rType[id] = type;
        rx0[id] = x0;
        rz0[id] = z0;
        rx1[id] = x1;
        rz1[id] = z1;
        rCeil[id] = ceil;
        rLit[id] = lit;
        for (int i = x0; i <= x1; i++)
            for (int j = z0; j <= z1; j++)
                roomOf[cell(i, j)] = id;
        return id;
    }

    private boolean free(int x0, int z0, int x1, int z1) {
        if (x0 < 0 || z0 < 0 || x1 >= N || z1 >= N) return false;
        for (int i = x0; i <= x1; i++)
            for (int j = z0; j <= z1; j++)
                if (roomOf[cell(i, j)] >= 0) return false;
        return true;
    }

    /** Free, with a one-cell ring of free cells (cells outside the grid count as free). */
    private boolean freeRing(int x0, int z0, int x1, int z1) {
        if (x0 < 1 || z0 < 1 || x1 >= N - 1 || z1 >= N - 1) return false;
        return free(Math.max(0, x0 - 1), Math.max(0, z0 - 1), Math.min(N - 1, x1 + 1), Math.min(N - 1, z1 + 1));
    }

    private void placeSpecialRooms(Random rnd) {
        startRoom = newRoom(T_START, N / 2 - 1, N / 2 - 1, N / 2, N / 2, FLOOR + 5, true);
        int wz = (WEST_EXIT_Z + R) / CELL, ez = (EAST_EXIT_Z + R) / CELL;
        newRoom(T_EXIT, 0, wz, 1, wz, FLOOR + 5, true);
        newRoom(T_EXIT, N - 2, ez, N - 1, ez, FLOOR + 5, true);

        // The lever room: 2x2 cells, well away from the start, on the west half so the
        // run from the lever to the exit fits in the escape timer.
        int minDist = Math.max(8, N / 5);
        for (int tries = 0; tries < 10000 && leverRoom < 0; tries++) {
            int i = 3 + rnd.nextInt(Math.max(1, N / 2 - 8)), j = 3 + rnd.nextInt(N - 7);
            int di = i - (N / 2 - 1), dj = j - (N / 2 - 1);
            if (di * di + dj * dj < minDist * minDist) continue;
            if (!freeRing(i, j, i + 1, j + 1)) continue;
            leverRoom = newRoom(T_LEVER, i, j, i + 1, j + 1, FLOOR + 6, true);
        }

        // Huge rooms with no purpose.
        int big = 0;
        int bigWanted = Math.max(2, (int) Math.round(16 * AREA));
        int bigMin = N >= 100 ? 7 : 5;
        for (int tries = 0; tries < 400 && big < bigWanted; tries++) {
            int w = bigMin + rnd.nextInt(bigMin - 1), h = bigMin + rnd.nextInt(bigMin - 1);
            int i = 1 + rnd.nextInt(N - w - 2), j = 1 + rnd.nextInt(N - h - 2);
            if (!freeRing(i, j, i + w - 1, j + h - 1)) continue;
            int id = newRoom(T_BIG, i, j, i + w - 1, j + h - 1, FLOOR + 12 + rnd.nextInt(7), rnd.nextFloat() < 0.55F);
            rPillars[id] = rnd.nextFloat() < 0.6F;
            rFloor[id] = (byte) (rnd.nextFloat() < 0.5F ? 0 : 3);
            if (rnd.nextFloat() < 0.45F) {
                int pw = 2 + rnd.nextInt(3), ph = 2 + rnd.nextInt(3);
                int pi = i + (w - pw) / 2, pj = j + (h - ph) / 2;
                for (int a = pi; a < pi + pw; a++)
                    for (int b = pj; b < pj + ph; b++)
                        pitCell[cell(a, b)] = true;
            }
            big++;
        }

        // Stairs up to the "second floor" (3 cells along X, 2 along Z).
        int stairs = 0;
        int stairsWanted = Math.max(3, (int) Math.round(30 * AREA));
        for (int tries = 0; tries < 2000 && stairs < stairsWanted; tries++) {
            int i = 1 + rnd.nextInt(N - 5), j = 1 + rnd.nextInt(N - 4);
            if (!freeRing(i, j, i + 2, j + 1)) continue;
            newRoom(T_STAIR, i, j, i + 2, j + 1, FLOOR + 11, rnd.nextFloat() < 0.8F);
            stairs++;
        }
    }

    private final List<int[]> sideDoors = new ArrayList<>();

    private void placeHalls(Random rnd) {
        int halls = 0;
        int hallsWanted = Math.max(30, (int) Math.round(900 * AREA));
        for (int tries = 0; tries < 20000 && halls < hallsWanted; tries++) {
            boolean alongX = rnd.nextBoolean();
            int len = N >= 100 ? 5 + rnd.nextInt(10) : 4 + rnd.nextInt(8);
            int i = rnd.nextInt(N), j = rnd.nextInt(N);
            int x1 = alongX ? i + len - 1 : i, z1 = alongX ? j : j + len - 1;
            if (!free(i, j, x1, z1)) continue;
            int id = newRoom(T_HALL, i, j, x1, z1, FLOOR + 5, rnd.nextFloat() < 0.75F);
            rFloor[id] = (byte) (rnd.nextFloat() < 0.75F ? 0 : 1);
            halls++;
            if (rnd.nextFloat() < 0.45F) {
                // A hallway lined with doors: little rooms on both sides.
                for (int k = 0; k < len; k++) {
                    int hi = alongX ? i + k : i, hj = alongX ? j : j + k;
                    for (int s = -1; s <= 1; s += 2) {
                        int si = alongX ? hi : hi + s, sj = alongX ? hj + s : hj;
                        if (!free(si, sj, si, sj) || rnd.nextFloat() < 0.12F) continue;
                        int side = newRoom(T_SIDE, si, sj, si, sj, FLOOR + 5, rnd.nextFloat() < 0.6F);
                        rFloor[side] = (byte) rnd.nextInt(3);
                        int edge;
                        if (alongX) edge = s < 0 ? hEdge(hi, hj) : hEdge(hi, hj + 1);
                        else edge = s < 0 ? vEdge(hi, hj) : vEdge(hi + 1, hj);
                        sideDoors.add(new int[]{edge, id, side});
                    }
                }
            }
        }
    }

    private void fillRooms(Random rnd) {
        int[] order = new int[N * N];
        for (int k = 0; k < order.length; k++) order[k] = k;
        for (int k = order.length - 1; k > 0; k--) {
            int s = rnd.nextInt(k + 1);
            int t = order[k];
            order[k] = order[s];
            order[s] = t;
        }
        for (int c : order) {
            if (roomOf[c] >= 0) continue;
            int i = ci(c), j = cj(c);
            int roll = rnd.nextInt(100), w, h;
            if (roll < 15) { w = 1; h = 1; }
            else if (roll < 40) { w = rnd.nextBoolean() ? 2 : 1; h = w == 2 ? 1 : 2; }
            else if (roll < 65) { w = 2; h = 2; }
            else if (roll < 85) { w = rnd.nextBoolean() ? 3 : 2; h = w == 3 ? 2 : 3; }
            else if (roll < 95) { w = 3; h = 3; }
            else { w = rnd.nextBoolean() ? 4 : 1; h = w == 4 ? 1 : 4; }
            while (!free(i, j, i + w - 1, j + h - 1)) {
                if (w >= h && w > 1) w--;
                else if (h > 1) h--;
                else break;
            }
            boolean pit = w == 1 && h == 1 && rnd.nextFloat() < 0.04F;
            int ceil = pit ? FLOOR + 5 : (rnd.nextFloat() < 0.2F ? FLOOR + 6 : FLOOR + 5);
            boolean lit = pit ? rnd.nextFloat() < 0.3F : rnd.nextFloat() < 0.72F;
            int id = newRoom(pit ? T_PIT : T_ROOM, i, j, i + w - 1, j + h - 1, ceil, lit);
            int f = rnd.nextInt(100);
            rFloor[id] = (byte) (f < 60 ? 0 : f < 75 ? 1 : f < 90 ? 2 : 3);
        }
    }

    private void openRoomInsides() {
        for (int i = 0; i < N; i++) {
            for (int j = 0; j < N; j++) {
                int r = roomOf[cell(i, j)];
                if (i + 1 < N && roomOf[cell(i + 1, j)] == r) {
                    int e = vEdge(i + 1, j);
                    edgeType[e] = OPEN;
                    shiftable[e] = rType[r] == T_HALL;
                }
                if (j + 1 < N && roomOf[cell(i, j + 1)] == r) {
                    int e = hEdge(i, j + 1);
                    edgeType[e] = OPEN;
                    shiftable[e] = rType[r] == T_HALL;
                }
            }
        }
    }

    /** Whether a room may have a doorway on this edge, seen from its cell c. */
    private boolean edgeAllowed(int room, int c, int edge) {
        byte t = rType[room];
        if (pitCell[c]) return false;
        if (t == T_STAIR) {
            // Only the south row may have doorways (the stairs run along the north row),
            // and never the north side.
            if (cj(c) != rz1[room]) return false;
            return edge != hEdge(ci(c), cj(c));
        }
        return true;
    }

    private int[] dsu;

    private int find(int a) {
        while (dsu[a] != a) {
            dsu[a] = dsu[dsu[a]];
            a = dsu[a];
        }
        return a;
    }

    private void makePassage(int edge, boolean door, Random rnd, boolean mayShift) {
        if (door) {
            edgeType[edge] = DOOR;
            edgeOff[edge] = (byte) (1 + rnd.nextInt(4));
        } else {
            edgeType[edge] = GAP;
            edgeOff[edge] = (byte) (1 + rnd.nextInt(3));
            shiftable[edge] = mayShift;
        }
    }

    private boolean fixedRoom(int r) {
        byte t = rType[r];
        return t == T_LEVER || t == T_START || t == T_EXIT || t == T_STAIR;
    }

    private void connect(Random rnd) {
        // Candidate edges for every pair of touching rooms.
        Map<Long, List<Integer>> pairs = new HashMap<>();
        for (int e = 0; e < EDGES; e++) {
            int[] cs = edgeCells(e);
            if (cs[0] < 0 || cs[1] < 0) continue;
            int a = roomOf[cs[0]], b = roomOf[cs[1]];
            if (a == b) continue;
            if (!edgeAllowed(a, cs[0], e) || !edgeAllowed(b, cs[1], e)) continue;
            long key = Math.min(a, b) * 1000003L + Math.max(a, b);
            List<Integer> l = pairs.get(key);
            if (l == null) pairs.put(key, l = new ArrayList<>());
            l.add(e);
        }
        dsu = new int[roomCount];
        for (int k = 0; k < roomCount; k++) dsu[k] = k;

        // Doors from door-lined hallways into their little side rooms.
        for (int[] sd : sideDoors) {
            int e = sd[0];
            edgeType[e] = DOOR;
            edgeOff[e] = (byte) (2 + rnd.nextInt(2));
            dsu[find(sd[2])] = find(sd[1]);
            long key = Math.min(sd[1], sd[2]) * 1000003L + Math.max(sd[1], sd[2]);
            pairs.remove(key);
        }

        List<Long> keys = new ArrayList<>(pairs.keySet());
        Collections.sort(keys); // HashMap order is not stable; keep the maze the same for a seed
        Collections.shuffle(keys, rnd);
        List<Long> unused = new ArrayList<>();
        List<Long> leverPairs = new ArrayList<>();
        for (long key : keys) {
            int a = (int) (key / 1000003L), b = (int) (key % 1000003L);
            if (a == leverRoom || b == leverRoom) {
                leverPairs.add(key);
                continue;
            }
            List<Integer> cand = pairs.get(key);
            if (find(a) != find(b)) {
                dsu[find(a)] = find(b);
                int e = cand.get(rnd.nextInt(cand.size()));
                makePassage(e, rnd.nextFloat() < 0.6F, rnd, !fixedRoom(a) && !fixedRoom(b));
            } else {
                unused.add(key);
            }
        }
        // Extra doorways: loops, so a closed hallway always has a way around, and lots of doors.
        for (long key : unused) {
            if (rnd.nextFloat() >= 0.3F) continue;
            int a = (int) (key / 1000003L), b = (int) (key % 1000003L);
            List<Integer> cand = pairs.get(key);
            int e = cand.get(rnd.nextInt(cand.size()));
            makePassage(e, rnd.nextFloat() < 0.7F, rnd, !fixedRoom(a) && !fixedRoom(b));
        }
        // The lever room: exactly two ways in, on different sides, never shifting.
        int made = 0;
        boolean firstVertical = false;
        for (long key : leverPairs) {
            List<Integer> cand = pairs.get(key);
            int e = cand.get(rnd.nextInt(cand.size()));
            if (made == 1 && isVertical(e) == firstVertical && cand.size() > 0) {
                boolean found = false;
                for (int c : cand) {
                    if (isVertical(c) != firstVertical) {
                        e = c;
                        found = true;
                        break;
                    }
                }
                if (!found) continue;
            }
            makePassage(e, made == 0, rnd, false);
            if (made == 0) firstVertical = isVertical(e);
            if (++made == 2) break;
        }
        if (made < 2) {
            for (long key : leverPairs) {
                if (made >= 2) break;
                for (int e : pairs.get(key)) {
                    if (edgeType[e] == WALL) {
                        makePassage(e, false, rnd, false);
                        made++;
                        break;
                    }
                }
            }
        }
    }

    // =====================================================================
    // what sits in the rooms
    // =====================================================================

    /** Bit mask over the 4x4 inside of a cell (bit (u-1)*4+(v-1) in NORTH frame terms: x, z). */
    private int reserved(int i, int j) {
        int mask = 0;
        for (int side = 0; side < 4; side++) {
            int e = sideEdge(i, j, side);
            byte t = edgeType[e];
            if (t == WALL) continue;
            int off = edgeOff[e];
            for (int u = 1; u <= 4; u++) {
                boolean hit;
                if (t == OPEN) hit = true;
                else if (t == DOOR) hit = u == alongToU(side, off);
                else hit = u == alongToU(side, off) || u == alongToU(side, off + 1);
                if (!hit) continue;
                for (int v = 1; v <= (t == OPEN ? 1 : 2); v++) {
                    mask |= bit(i, j, side, u, v);
                }
            }
        }
        if (leverPos != null && roomOf[cell(i, j)] == leverRoom) {
            int lx = leverPos.getX() + R - i * CELL, lz = leverPos.getZ() + R - j * CELL;
            if (lx >= 1 && lx <= 4 && lz >= 1 && lz <= 4) mask |= 1 << ((lx - 1) * 4 + (lz - 1));
        }
        return mask;
    }

    /** Converts an edge offset (along increasing x' or z') into the frame's u for that side. */
    private static int alongToU(int side, int off) {
        switch (side) {
            case NORTH: case EAST: return off;
            default: return CELL - off;
        }
    }

    private static int bit(int i, int j, int side, int u, int v) {
        int lx = frameX(i, side, u, v) - i * CELL, lz = frameZ(j, side, u, v) - j * CELL;
        if (lx < 1 || lx > 4 || lz < 1 || lz > 4) return 0;
        return 1 << ((lx - 1) * 4 + (lz - 1));
    }

    private void addFeature(Feature f) {
        List<Feature> l = features.get(f.cell);
        if (l == null) features.put(f.cell, l = new ArrayList<>());
        l.add(f);
        if (f.kind == F_CLOSET) {
            int i = ci(f.cell), j = cj(f.cell);
            BlockPos in = world(frameX(i, f.side, f.u, 1), f.baseY, frameZ(j, f.side, f.u, 1));
            BlockPos door = world(frameX(i, f.side, f.u, 2), f.baseY, frameZ(j, f.side, f.u, 2));
            Closet c = new Closet(in, door);
            closets.put(in.toLong(), c);
            closetList.add(c);
        }
    }

    /** Blocks (u, v) a feature needs, anchored at u. */
    private static int[][] footprint(byte kind, int u) {
        switch (kind) {
            case F_BED: return new int[][]{{u, 1}, {u + 1, 1}};
            case F_CLOSET: return new int[][]{{u - 1, 1}, {u, 1}, {u + 1, 1}, {u - 1, 2}, {u, 2}, {u + 1, 2}, {u + 1, 3}, {u, 3}};
            case F_SIGN: return new int[][]{{u, 3}};
            default: return new int[][]{{u, 1}};
        }
    }

    /** Tries to put a feature against a solid wall of a cell. */
    private boolean tryPlace(int c, byte kind, Random rnd, boolean[] used) {
        if (used[c] || pitCell[c]) return false;
        int i = ci(c), j = cj(c);
        int res = reserved(i, j);
        int startSide = rnd.nextInt(4);
        for (int s = 0; s < 4; s++) {
            int side = (startSide + s) % 4;
            if (kind != F_SIGN && edgeType[sideEdge(i, j, side)] != WALL) continue;
            int u = kind == F_CLOSET ? 2 + rnd.nextInt(2) : kind == F_BED ? 1 + rnd.nextInt(3) : 1 + rnd.nextInt(4);
            int need = 0;
            for (int[] p : footprint(kind, u)) {
                if (p[0] < 1 || p[0] > 4) {
                    need = -1;
                    break;
                }
                need |= bit(i, j, side, p[0], p[1]);
            }
            if (need == -1 || (need & res) != 0) continue;
            used[c] = true;
            addFeature(new Feature(kind, c, side, u, FLOOR + 1, rnd.nextInt(Integer.MAX_VALUE)));
            return true;
        }
        return false;
    }

    private void placeFeatures() {
        boolean[] used = new boolean[N * N];
        for (int r = 0; r < roomCount; r++) {
            Random rnd = new Random(seed ^ (r * 0x9E3779B97F4A7C15L) ^ 0xC105E7L);
            int x0 = rx0[r], z0 = rz0[r], x1 = rx1[r], z1 = rz1[r];
            List<Integer> cells = new ArrayList<>();
            for (int i = x0; i <= x1; i++)
                for (int j = z0; j <= z1; j++)
                    cells.add(cell(i, j));
            Collections.shuffle(cells, rnd);
            switch (rType[r]) {
                case T_ROOM: {
                    int roll = rnd.nextInt(100);
                    byte main = roll < 52 ? -1 : roll < 60 ? F_FURNACE : roll < 70 ? F_CHEST : roll < 77 ? F_NOTEBOOK
                            : roll < 84 ? F_BED : roll < 92 ? F_CLOSET : F_SIGN;
                    if (main >= 0) placeOne(cells, main, rnd, used);
                    if (main == F_FURNACE && rnd.nextBoolean()) placeOne(cells, F_FURNACE, rnd, used);
                    if (rnd.nextFloat() < 0.22F) placeOne(cells, F_CLOSET, rnd, used);
                    if (rnd.nextFloat() < 0.07F) placeOne(cells, F_SIGN, rnd, used);
                    break;
                }
                case T_SIDE: {
                    int roll = rnd.nextInt(100);
                    byte main = roll < 52 ? -1 : roll < 70 ? F_CLOSET : roll < 78 ? F_CHEST : roll < 84 ? F_NOTEBOOK
                            : roll < 90 ? F_BED : roll < 95 ? F_FURNACE : F_SIGN;
                    if (main >= 0) placeOne(cells, main, rnd, used);
                    break;
                }
                case T_HALL:
                    for (int c : cells) {
                        float f = rnd.nextFloat();
                        if (f < 0.10F) tryPlace(c, F_CLOSET, rnd, used);
                        else if (f < 0.14F) tryPlace(c, F_SIGN, rnd, used);
                    }
                    break;
                case T_BIG:
                    if (rnd.nextFloat() < 0.25F) placeOne(cells, F_SIGN, rnd, used);
                    break;
                case T_STAIR:
                    stairClosets(r, rnd);
                    break;
                default:
                    break;
            }
        }
    }

    private void placeOne(List<Integer> cells, byte kind, Random rnd, boolean[] used) {
        for (int c : cells) {
            if (tryPlace(c, kind, rnd, used)) return;
        }
    }

    /** The "second floor": a room full of closets above the stairs. */
    private void stairClosets(int r, Random rnd) {
        int i0 = rx0[r], j0 = rz0[r];
        int y = FLOOR + 6;
        // north wall (cells i0+1 and i0+2, row j0), clear of the stairwell
        addFeature(new Feature(F_CLOSET, cell(i0 + 1, j0), NORTH, 4, y, rnd.nextInt()));
        addFeature(new Feature(F_CLOSET, cell(i0 + 2, j0), NORTH, 2, y, rnd.nextInt()));
        // south wall (row j0+1), u counts from east to west there
        for (int k = 0; k < 3; k++) {
            addFeature(new Feature(F_CLOSET, cell(i0 + k, j0 + 1), SOUTH, 3, y, rnd.nextInt()));
        }
    }

    private void placeLever(Random rnd) {
        if (leverRoom < 0) {
            // Should never happen; fall back to a spot near the start room.
            leverPos = new BlockPos(30, FLOOR + 1, 30);
            return;
        }
        int bx0 = rx0[leverRoom] * CELL + 2, bz0 = rz0[leverRoom] * CELL + 2;
        int x = bx0 + rnd.nextInt(7), z = bz0 + rnd.nextInt(7);
        leverPos = world(x, FLOOR + 1, z);
    }
}
