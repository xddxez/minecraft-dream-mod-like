package com.thequiet.world;

import net.minecraft.block.BlockDoor;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.EnumFacing;
import net.minecraft.world.chunk.ChunkPrimer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * The view from the bridge: enormous smooth trunks of stone and bedrock rising out of the fog
 * and hanging from the sky, splitting again and again into thinner branches that arch across.
 * Far away, other bridges nobody can reach.
 *
 * Each trunk is grown once per world as a chain of curved (cubic Bezier) segments, sampled into
 * overlapping spheres. Spheres are indexed by chunk so each chunk only fills what touches it.
 */
public final class BridgeScenery {
    private static final int R = MazeLayout.R;
    private static final int BZ = MazeLayout.WEST_EXIT_Z;
    /** Scenery lives between these X values (west of the maze). */
    private static final int X_MIN = -R - 300, X_MAX = -R - 3;

    private static final IBlockState STONE = Blocks.STONE.getDefaultState();
    private static final IBlockState BEDROCK = Blocks.BEDROCK.getDefaultState();
    private static final IBlockState PLANK = Blocks.PLANKS.getDefaultState();
    private static final IBlockState FENCE = Blocks.OAK_FENCE.getDefaultState();

    private static final Map<Long, BridgeScenery> CACHE = new HashMap<>();

    public static synchronized BridgeScenery get(long seed) {
        BridgeScenery s = CACHE.get(seed);
        if (s == null) {
            s = new BridgeScenery(seed);
            CACHE.clear();
            CACHE.put(seed, s);
        }
        return s;
    }

    private final long seed;
    /** Spheres as {x, y, z, r}, grouped by chunk key. */
    private final Map<Long, List<float[]>> byChunk = new HashMap<>();

    private BridgeScenery(long seed) {
        this.seed = seed;
        Random rnd = new Random(seed ^ 0xB12D6E5L);
        for (int k = 0; k < 8; k++) tree(rnd, true);
        for (int k = 0; k < 6; k++) tree(rnd, false);
    }

    private static long key(int cx, int cz) {
        return ((long) cx << 32) ^ (cz & 0xffffffffL);
    }

    // ---------------------------------------------------------------------
    // growing

    private void tree(Random rnd, boolean rising) {
        double x, z;
        do {
            x = -R - 240 + rnd.nextDouble() * 220;
            z = -200 + rnd.nextDouble() * 360;
        } while (Math.abs(z - BZ) < 25);
        double y = rising ? -8 : 268;
        double r = rising ? 9 + rnd.nextDouble() * 4 : 8 + rnd.nextDouble() * 3;
        double s = rising ? 1 : -1;
        double[] dir = norm(new double[]{(rnd.nextDouble() - 0.5) * 0.5, s, (rnd.nextDouble() - 0.5) * 0.5});
        branch(rnd, new double[]{x, y, z}, dir, r, 0, s);
    }

    private void branch(Random rnd, double[] p0, double[] d0, double r0, int depth, double s) {
        if (r0 < 1.4 || depth > 6) return;
        double len = Math.max(18, Math.min(60, r0 * (5 + rnd.nextDouble() * 4)));
        // The end direction curls: a little random twist plus a pull that makes the branches arch over.
        double[] d1 = rotate(d0, randomPerp(rnd, d0), Math.toRadians(10 + rnd.nextDouble() * 25));
        d1[1] -= s * (0.12 + 0.06 * depth);
        d1 = norm(d1);
        double[] p3 = add(p0, add(scale(d0, len * 0.5), scale(d1, len * 0.5)));
        double[] p1 = add(p0, scale(d0, len / 3));
        double[] p2 = add(p3, scale(d1, -len / 3));
        double r1 = r0 * 0.82;

        double step = Math.max(0.6, 0.35 * Math.min(r0, r1));
        int n = Math.max(2, (int) Math.ceil(len / step));
        for (int k = 0; k <= n; k++) {
            double t = (double) k / n, u = 1 - t;
            double bx = u * u * u * p0[0] + 3 * u * u * t * p1[0] + 3 * u * t * t * p2[0] + t * t * t * p3[0];
            double by = u * u * u * p0[1] + 3 * u * u * t * p1[1] + 3 * u * t * t * p2[1] + t * t * t * p3[1];
            double bz = u * u * u * p0[2] + 3 * u * u * t * p1[2] + 3 * u * t * t * p2[2] + t * t * t * p3[2];
            sphere(bx, by, bz, r0 + (r1 - r0) * t);
        }

        int children = depth == 0 ? 3 : 2 + rnd.nextInt(2);
        double[] axis = randomPerp(rnd, d1);
        for (int c = 0; c < children; c++) {
            // Spread the children around the parent's direction, each turned 20-45 degrees away.
            double around = (Math.PI * 2 * c) / children + rnd.nextDouble() * 0.8;
            double[] spin = rotate(axis, d1, around);
            double[] cd = norm(rotate(d1, spin, Math.toRadians(20 + rnd.nextDouble() * 25)));
            double cr = r1 * (0.6 + rnd.nextDouble() * 0.2);
            branch(rnd, p3, cd, cr, depth + 1, s);
        }
    }

    private void sphere(double x, double y, double z, double r) {
        if (y + r < 0 || y - r > 255) return;
        if (x - r > X_MAX || x + r < X_MIN) return;
        float[] sp = {(float) x, (float) y, (float) z, (float) r};
        int cx0 = (int) Math.floor((x - r) / 16), cx1 = (int) Math.floor((x + r) / 16);
        int cz0 = (int) Math.floor((z - r) / 16), cz1 = (int) Math.floor((z + r) / 16);
        for (int cx = cx0; cx <= cx1; cx++) {
            for (int cz = cz0; cz <= cz1; cz++) {
                byChunk.computeIfAbsent(key(cx, cz), k -> new ArrayList<>()).add(sp);
            }
        }
    }

    // ---------------------------------------------------------------------
    // filling a chunk

    public void fill(ChunkPrimer primer, int chunkX, int chunkZ) {
        int bx = chunkX * 16, bz = chunkZ * 16;
        if (bx > X_MAX || bx + 15 < X_MIN) return;
        List<float[]> spheres = byChunk.get(key(chunkX, chunkZ));
        if (spheres != null) {
            for (float[] sp : spheres) {
                float r = sp[3], r2 = r * r;
                int x0 = Math.max(bx, (int) Math.floor(sp[0] - r)), x1 = Math.min(bx + 15, (int) Math.ceil(sp[0] + r));
                int z0 = Math.max(bz, (int) Math.floor(sp[2] - r)), z1 = Math.min(bz + 15, (int) Math.ceil(sp[2] + r));
                int y0 = Math.max(0, (int) Math.floor(sp[1] - r)), y1 = Math.min(255, (int) Math.ceil(sp[1] + r));
                for (int x = x0; x <= x1; x++) {
                    if (x > X_MAX) continue;
                    float dx = x + 0.5F - sp[0];
                    for (int z = z0; z <= z1; z++) {
                        float dz = z + 0.5F - sp[2];
                        float dxz = dx * dx + dz * dz;
                        if (dxz > r2) continue;
                        for (int y = y0; y <= y1; y++) {
                            float dy = y + 0.5F - sp[1];
                            if (dxz + dy * dy > r2) continue;
                            if (keepOut(x, y, z)) continue;
                            int lx = x - bx, lz = z - bz;
                            if (primer.getBlockState(lx, y, lz).getBlock() != Blocks.AIR) continue;
                            primer.setBlockState(lx, y, lz, material(x, y, z));
                        }
                    }
                }
            }
        }
        farBridges(primer, bx, bz);
    }

    /** Leaves room around the bridge, the basement and the maze. */
    private static boolean keepOut(int x, int y, int z) {
        if (x >= -R - 2) return true;
        return x >= -R - 162 && Math.abs(z - BZ) <= 8 && y >= 46 && y <= 72; // bridge and cobblestone hallway
    }

    /** Patches of bedrock and stone that flow along the surface. */
    private IBlockState material(int x, int y, int z) {
        double n = noise(x / 7.0, y / 7.0, z / 7.0) * 0.65 + noise(x / 2.5, y / 2.5, z / 2.5) * 0.35;
        return n > 0.55 ? BEDROCK : STONE;
    }

    private double noise(double x, double y, double z) {
        int xi = (int) Math.floor(x), yi = (int) Math.floor(y), zi = (int) Math.floor(z);
        double fx = smooth(x - xi), fy = smooth(y - yi), fz = smooth(z - zi);
        double c000 = rnd(xi, yi, zi), c100 = rnd(xi + 1, yi, zi), c010 = rnd(xi, yi + 1, zi), c110 = rnd(xi + 1, yi + 1, zi);
        double c001 = rnd(xi, yi, zi + 1), c101 = rnd(xi + 1, yi, zi + 1), c011 = rnd(xi, yi + 1, zi + 1), c111 = rnd(xi + 1, yi + 1, zi + 1);
        double a = lerp(fx, c000, c100), b = lerp(fx, c010, c110), c = lerp(fx, c001, c101), d = lerp(fx, c011, c111);
        return lerp(fz, lerp(fy, a, b), lerp(fy, c, d));
    }

    private double rnd(int x, int y, int z) {
        long h = seed ^ (x * 0x9E3779B97F4A7C15L) ^ (y * 0xC2B2AE3D27D4EB4FL) ^ (z * 0x165667B19E3779F9L);
        h ^= h >>> 31;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 29;
        return (h & 0xFFFFFF) / (double) 0xFFFFFF;
    }

    private static double smooth(double t) {
        return t * t * (3 - 2 * t);
    }

    private static double lerp(double t, double a, double b) {
        return a + (b - a) * t;
    }

    // ---------------------------------------------------------------------
    // bridges nobody can reach

    private static void put(ChunkPrimer p, int bx, int bz, int x, int y, int z, IBlockState s) {
        if (x < bx || x > bx + 15 || z < bz || z > bz + 15 || y < 0 || y > 255) return;
        p.setBlockState(x - bx, y, z - bz, s);
    }

    /** A plank bridge along X with fence railings; `gapEvery` > 0 knocks holes in it. */
    private static void bridgeX(ChunkPrimer p, int bx, int bz, int z, int y, int xa, int xb, int gapEvery) {
        for (int x = Math.max(xa, bx); x <= Math.min(xb, bx + 15); x++) {
            if (gapEvery > 0 && Math.floorMod(x * 31 + z, gapEvery) < 3) continue;
            for (int dz = -2; dz <= 2; dz++) put(p, bx, bz, x, y, z + dz, PLANK);
            put(p, bx, bz, x, y + 1, z - 2, FENCE);
            put(p, bx, bz, x, y + 1, z + 2, FENCE);
        }
    }

    private static void bridgeZ(ChunkPrimer p, int bx, int bz, int x, int y, int za, int zb) {
        for (int z = Math.max(za, bz); z <= Math.min(zb, bz + 15); z++) {
            for (int dx = -2; dx <= 2; dx++) put(p, bx, bz, x + dx, y, z, PLANK);
            put(p, bx, bz, x - 2, y + 1, z, FENCE);
            put(p, bx, bz, x + 2, y + 1, z, FENCE);
        }
    }

    private static void farBridges(ChunkPrimer p, int bx, int bz) {
        bridgeX(p, bx, bz, BZ - 70, 70, -R - 210, -R - 30, 0);
        bridgeX(p, bx, bz, BZ + 95, 40, -R - 190, -R - 40, 17);
        bridgeZ(p, bx, bz, -R - 150, 85, BZ - 170, BZ - 40);
        bridgeX(p, bx, bz, BZ + 40, 20, -R - 125, -R - 25, 0);
        // A door standing alone in the middle of the first bridge.
        int dx = -R - 120, dz = BZ - 70;
        IBlockState lower = Blocks.OAK_DOOR.getDefaultState().withProperty(BlockDoor.FACING, EnumFacing.EAST)
                .withProperty(BlockDoor.HALF, BlockDoor.EnumDoorHalf.LOWER);
        IBlockState upper = Blocks.OAK_DOOR.getDefaultState().withProperty(BlockDoor.FACING, EnumFacing.EAST)
                .withProperty(BlockDoor.HALF, BlockDoor.EnumDoorHalf.UPPER);
        put(p, bx, bz, dx, 71, dz, lower);
        put(p, bx, bz, dx, 72, dz, upper);
    }

    // ---------------------------------------------------------------------
    // vectors

    private static double[] add(double[] a, double[] b) {
        return new double[]{a[0] + b[0], a[1] + b[1], a[2] + b[2]};
    }

    private static double[] scale(double[] a, double s) {
        return new double[]{a[0] * s, a[1] * s, a[2] * s};
    }

    private static double[] norm(double[] a) {
        double l = Math.sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]);
        return l < 1e-9 ? new double[]{0, 1, 0} : scale(a, 1 / l);
    }

    private static double[] cross(double[] a, double[] b) {
        return new double[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }

    private static double[] randomPerp(Random rnd, double[] d) {
        double[] v = norm(new double[]{rnd.nextDouble() - 0.5, rnd.nextDouble() - 0.5, rnd.nextDouble() - 0.5});
        double[] c = cross(d, v);
        return norm(c);
    }

    /** Rotates v around a unit axis by angle (Rodrigues). */
    private static double[] rotate(double[] v, double[] axis, double angle) {
        double c = Math.cos(angle), s = Math.sin(angle);
        double[] k = norm(axis);
        double[] kxv = cross(k, v);
        double kdv = k[0] * v[0] + k[1] * v[1] + k[2] * v[2];
        return new double[]{
                v[0] * c + kxv[0] * s + k[0] * kdv * (1 - c),
                v[1] * c + kxv[1] * s + k[1] * kdv * (1 - c),
                v[2] * c + kxv[2] * s + k[2] * kdv * (1 - c)
        };
    }
}
