package com.thequiet.logic;

import com.thequiet.TheQuiet;
import com.thequiet.net.StageMessage;
import com.thequiet.util.PlayerData;
import com.thequiet.util.QuietDamage;
import com.thequiet.util.Scheduler;
import com.thequiet.util.Teleport;
import com.thequiet.world.QuietData;
import net.minecraft.block.Block;
import net.minecraft.block.BlockLeaves;
import net.minecraft.block.BlockLog;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameRules;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.DimensionManager;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What happens after you get out of the plank rooms.
 *
 * Stage 1: you are back at world spawn. Walk away and the trees start to die: from 100 blocks out
 * some have no leaves, by 300 none do, and from 400 there are no trees at all. Once you have been
 * 450 blocks out, every tree everywhere is gone, and a 50 by 50 by 100 bedrock monument stands at spawn.
 * Stage 2: come within 10 blocks of it and you die a moment later, then wake up on top of it at midnight.
 * The moon is black with a small red dot. Look at it, then look away, and you die again.
 * Stage 3: you wake up inside the monument, where every texture is wrong. There is no way out.
 */
public final class Afterlife {
    public static final int NONE = 0, WALK = 1, TOP = 2, INSIDE = 3;

    /** The monument: 50 by 50 blocks, 100 tall, walls and floor two blocks thick. */
    public static final int SIZE = 50, HEIGHT = 100;
    private static final int NEAR = 10;
    private static final double LEAFLESS_START = 100, LEAFLESS_ALL = 300, GONE_AT = 400, ALL_GONE_AT = 450;
    /** Most blocks changed per tick by the tree clean-up, so the server keeps up. */
    private static final int TREE_BUDGET = 1500;

    /** Chunks already handled this session: 1 = normal rules, 2 = every tree gone. */
    private static final Map<Long, Integer> DONE = new HashMap<>();
    private static int[][] order;

    private static final IBlockState AIR = Blocks.AIR.getDefaultState();
    private static final IBlockState BEDROCK = Blocks.BEDROCK.getDefaultState();
    private static final IBlockState GLOW = Blocks.GLOWSTONE.getDefaultState();
    private static final Block[] FLOOR = {
            Blocks.STONE, Blocks.GRASS, Blocks.DIRT, Blocks.PLANKS, Blocks.COBBLESTONE, Blocks.BRICK_BLOCK,
            Blocks.SANDSTONE, Blocks.GOLD_ORE, Blocks.DIAMOND_ORE, Blocks.BOOKSHELF, Blocks.NETHERRACK,
            Blocks.END_STONE, Blocks.QUARTZ_BLOCK, Blocks.PRISMARINE, Blocks.MOSSY_COBBLESTONE, Blocks.STONEBRICK,
            Blocks.IRON_BLOCK, Blocks.LAPIS_BLOCK, Blocks.MELON_BLOCK, Blocks.PUMPKIN, Blocks.NOTEBLOCK,
            Blocks.CRAFTING_TABLE, Blocks.FURNACE, Blocks.SOUL_SAND, Blocks.HAY_BLOCK, Blocks.SLIME_BLOCK
    };

    private Afterlife() {}

    public static int stage(EntityPlayer p) {
        return PlayerData.get(p).getInteger("after");
    }

    /** True for anyone who has escaped the plank rooms: the thing in the overworld leaves them alone. */
    public static boolean isIn(EntityPlayer p) {
        return stage(p) > NONE;
    }

    /** Called when the player walks through the dark oak door. */
    public static void start(EntityPlayerMP p) {
        NBTTagCompound d = PlayerData.get(p);
        d.setInteger("after", WALK);
        d.removeTag("monDie");
        d.removeTag("moonLook");
    }

    public static void clear(NBTTagCompound d) {
        d.setInteger("after", NONE);
        d.removeTag("monDie");
        d.removeTag("moonLook");
    }

    public static void reset() {
        DONE.clear();
    }

    // ---------- main loop ----------

    public static void tick(WorldServer ow, QuietData data) {
        long t = ow.getTotalWorldTime();
        BlockPos spawn = ow.getSpawnPoint();
        List<EntityPlayerMP> after = new ArrayList<>();
        boolean night = false;
        for (EntityPlayerMP p : ow.getMinecraftServer().getPlayerList().getPlayers()) {
            NBTTagCompound d = PlayerData.get(p);
            int st = d.getInteger("after");
            if (t % 20 == 0 && p.dimension == 0) {
                TheQuiet.NET.sendTo(new StageMessage(st), p);
            }
            if (st <= NONE || p.dimension != 0) continue;
            after.add(p);
            if (st >= TOP) night = true;
            if (p.isDead) continue;
            if (st == WALK) {
                double dx = p.posX - spawn.getX(), dz = p.posZ - spawn.getZ();
                int dist = (int) Math.sqrt(dx * dx + dz * dz);
                if (dist > data.afterMax) {
                    data.afterMax = dist;
                    data.markDirty();
                }
                if (data.monumentBuilt) nearMonument(ow, p, d, data);
            } else if (st == TOP) {
                moonCheck(ow, p, d);
            }
        }
        if (!data.treesGone && data.afterMax >= ALL_GONE_AT) {
            data.treesGone = true;
            data.markDirty();
        }
        if (data.treesGone && !data.monumentBuilt) buildMonument(ow, data);
        if (night) lockNight(ow);
        if (!after.isEmpty()) processTrees(ow, data, after, spawn);
    }

    // ---------- the monument ----------

    private static void nearMonument(WorldServer ow, EntityPlayerMP p, NBTTagCompound d, QuietData data) {
        int x0 = data.monumentX - SIZE / 2, z0 = data.monumentZ - SIZE / 2;
        double dx = Math.max(0, Math.max(x0 - p.posX, p.posX - (x0 + SIZE)));
        double dz = Math.max(0, Math.max(z0 - p.posZ, p.posZ - (z0 + SIZE)));
        if (d.hasKey("monDie")) {
            int left = d.getInteger("monDie") - 1;
            if (left > 0) {
                d.setInteger("monDie", left);
                return;
            }
            d.removeTag("monDie");
            d.setInteger("after", TOP);
            QuietDamage.killInDimension(p);
        } else if (dx * dx + dz * dz <= NEAR * NEAR) {
            d.setInteger("monDie", 20 + ow.rand.nextInt(81)); // one to five seconds, no warning
        }
    }

    /** Monument layout, local coords: lx, lz 0..49, ly 0..99 from the bottom layer. */
    private static IBlockState monumentBlock(long seed, int lx, int ly, int lz) {
        boolean outer = lx == 0 || lz == 0 || lx == SIZE - 1 || lz == SIZE - 1 || ly == 0 || ly == HEIGHT - 1;
        if (outer) return BEDROCK;
        boolean inner = lx == 1 || lz == 1 || lx == SIZE - 2 || lz == SIZE - 2 || ly == HEIGHT - 2;
        if (ly == 1) {
            if (!inner && lx % 6 == 3 && lz % 6 == 3) return GLOW;
            if (inner) return BEDROCK;
            long h = (lx * 341873128712L + lz * 132897987541L + seed) * 0x5DEECE66DL;
            return FLOOR[(int) ((h >>> 17) % FLOOR.length)].getDefaultState();
        }
        if (inner) {
            boolean wallX = lx == 1 || lx == SIZE - 2;
            int along = wallX ? lz : lx;
            if (ly != HEIGHT - 2 && along % 8 == 4 && ly % 12 == 6) return GLOW;
            return BEDROCK;
        }
        return AIR;
    }

    private static void buildMonument(WorldServer ow, QuietData data) {
        if (!data.monumentPlaced) {
            BlockPos spawn = ow.getSpawnPoint();
            int ground = ow.getTopSolidOrLiquidBlock(spawn).getY();
            data.monumentX = spawn.getX();
            data.monumentZ = spawn.getZ();
            data.monumentY = MathHelper.clamp(ground - 2, 1, 255 - HEIGHT);
            data.monumentProgress = 0;
            data.monumentPlaced = true;
            data.markDirty();
        }
        int x0 = data.monumentX - SIZE / 2, z0 = data.monumentZ - SIZE / 2, y0 = data.monumentY;
        long seed = ow.getSeed();
        int total = SIZE * SIZE * HEIGHT;
        int checks = 0, sets = 0;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        while (data.monumentProgress < total && checks < 20000 && sets < 2000) {
            int i = data.monumentProgress;
            int ly = i / (SIZE * SIZE), rem = i % (SIZE * SIZE);
            int lx = rem / SIZE, lz = rem % SIZE;
            pos.setPos(x0 + lx, y0 + ly, z0 + lz);
            if (!ow.isBlockLoaded(pos)) break; // try again next tick
            IBlockState want = monumentBlock(seed, lx, ly, lz);
            if (ow.getBlockState(pos) != want) {
                ow.setBlockState(pos.toImmutable(), want, 2);
                sets++;
            }
            data.monumentProgress++;
            checks++;
        }
        if (data.monumentProgress >= total) data.monumentBuilt = true;
        data.markDirty();
    }

    // ---------- the moon ----------

    private static void moonCheck(WorldServer ow, EntityPlayerMP p, NBTTagCompound d) {
        double th = ow.getCelestialAngle(1.0F) * Math.PI * 2.0;
        Vec3d moon = new Vec3d(Math.sin(th), -Math.cos(th), 0);
        double dot = p.getLookVec().dotProduct(moon);
        int seen = d.getInteger("moonLook");
        if (dot > 0.985) {
            if (seen < 10000) d.setInteger("moonLook", seen + 1);
        } else if (seen >= 10 && dot < 0.9) {
            // You looked at it, then looked away.
            d.setInteger("moonLook", 0);
            d.setInteger("after", INSIDE);
            QuietDamage.killInDimension(p);
        }
    }

    /** Midnight, clear sky, and it stays that way. */
    private static void lockNight(WorldServer ow) {
        GameRules rules = ow.getGameRules();
        if (rules.getBoolean("doDaylightCycle")) rules.setOrCreateGameRule("doDaylightCycle", "false");
        long time = ow.getWorldTime();
        long mod = Math.floorMod(time, 24000L);
        if (mod != 18000L) ow.setWorldTime(time - mod + 18000L);
        if (ow.getWorldInfo().isRaining() || ow.getWorldInfo().isThundering()) {
            ow.getWorldInfo().setRaining(false);
            ow.getWorldInfo().setThundering(false);
        }
    }

    /** Called on respawn; true if this player belongs on or in the monument. */
    public static boolean onRespawn(EntityPlayerMP p) {
        if (stage(p) < TOP) return false;
        Scheduler.later(2, () -> place(p));
        return true;
    }

    private static void place(EntityPlayerMP p) {
        WorldServer ow = DimensionManager.getWorld(0);
        if (ow == null) return;
        QuietData data = QuietData.get(ow);
        if (!data.monumentPlaced) return;
        NBTTagCompound d = PlayerData.get(p);
        d.setInteger("moonLook", 0);
        double x = data.monumentX + 0.5, z = data.monumentZ + 0.5;
        if (stage(p) == TOP) {
            Teleport.to(p, 0, x, data.monumentY + HEIGHT, z, 0F);
            ow.setWorldTime(ow.getWorldTime() - Math.floorMod(ow.getWorldTime(), 24000L) + 18000L);
        } else {
            Teleport.to(p, 0, x, data.monumentY + 2, z, 0F);
        }
        if (p.interactionManager.getGameType() != GameType.SURVIVAL) p.setGameType(GameType.SURVIVAL);
    }

    // ---------- the trees ----------

    private static int[][] order() {
        if (order == null) {
            List<int[]> list = new ArrayList<>();
            for (int x = -16; x <= 16; x++) {
                for (int z = -16; z <= 16; z++) list.add(new int[]{x, z, x * x + z * z});
            }
            list.sort((a, b) -> Integer.compare(a[2], b[2]));
            order = list.toArray(new int[0][]);
        }
        return order;
    }

    private static boolean ready(WorldServer ow, int cx, int cz) {
        for (int i = 0; i < 4; i++) {
            Chunk c = ow.getChunkProvider().getLoadedChunk(cx - (i & 1), cz - (i >> 1));
            if (c == null || !c.isTerrainPopulated()) return false;
        }
        return true;
    }

    private static void processTrees(WorldServer ow, QuietData data, List<EntityPlayerMP> players, BlockPos spawn) {
        int target = data.treesGone ? 2 : 1;
        int view = Math.min(16, ow.getMinecraftServer().getPlayerList().getViewDistance());
        int budget = TREE_BUDGET, chunks = 0;
        for (EntityPlayerMP p : players) {
            int pcx = MathHelper.floor(p.posX) >> 4, pcz = MathHelper.floor(p.posZ) >> 4;
            for (int[] o : order()) {
                if (o[2] > view * view) break;
                int cx = pcx + o[0], cz = pcz + o[1];
                long key = ChunkPos.asLong(cx, cz);
                Integer done = DONE.get(key);
                if (done != null && done >= target) continue;
                if (!ready(ow, cx, cz)) continue;
                budget -= processChunk(ow, data, cx, cz, spawn);
                DONE.put(key, target);
                if (budget <= 0 || ++chunks >= 4) return;
            }
        }
    }

    private static double dist(BlockPos a, BlockPos spawn) {
        double dx = a.getX() - spawn.getX(), dz = a.getZ() - spawn.getZ();
        return Math.sqrt(dx * dx + dz * dz);
    }

    private static boolean isLog(IBlockState s) {
        return s.getBlock() instanceof BlockLog;
    }

    private static boolean isGround(IBlockState s) {
        Block b = s.getBlock();
        return b == Blocks.DIRT || b == Blocks.GRASS || b == Blocks.MYCELIUM;
    }

    /** Leaves that grew there (not ones a player placed), and what hangs off them. */
    private static boolean isLeafy(IBlockState s) {
        Block b = s.getBlock();
        if (b == Blocks.VINE || b == Blocks.COCOA) return true;
        if (!(b instanceof BlockLeaves)) return false;
        if (s.getPropertyKeys().contains(BlockLeaves.DECAYABLE)) return s.getValue(BlockLeaves.DECAYABLE);
        return true;
    }

    private static double leaflessChance(double d) {
        if (d < LEAFLESS_START) return 0;
        if (d >= LEAFLESS_ALL) return 1;
        return 0.1 + 0.9 * (d - LEAFLESS_START) / (LEAFLESS_ALL - LEAFLESS_START);
    }

    private static double treeRoll(BlockPos base, long seed) {
        long h = base.toLong() * 0x9E3779B97F4A7C15L ^ seed;
        h ^= h >>> 31;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 29;
        return (h >>> 11) / (double) (1L << 53);
    }

    /** Returns how many blocks it changed. */
    private static int processChunk(WorldServer ow, QuietData data, int cx, int cz, BlockPos spawn) {
        int bx = cx << 4, bz = cz << 4;
        BlockPos centre = new BlockPos(bx + 8, 0, bz + 8);
        if (!data.treesGone && dist(centre, spawn) + 12 < LEAFLESS_START) return 0;
        Chunk c = ow.getChunkProvider().getLoadedChunk(cx, cz);
        if (c == null) return 0;
        boolean removeAllHere = data.treesGone || dist(centre, spawn) - 12 >= GONE_AT;
        List<BlockPos> bases = new ArrayList<>();
        List<BlockPos> strays = new ArrayList<>();
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int top = Math.min(255, c.getHeightValue(lx, lz));
                for (int y = top; y >= Math.max(1, top - 45); y--) {
                    IBlockState s = c.getBlockState(lx, y, lz);
                    if (isLog(s)) {
                        if (isGround(c.getBlockState(lx, y - 1, lz))) bases.add(new BlockPos(bx + lx, y, bz + lz));
                    } else if (removeAllHere && isLeafy(s)) {
                        strays.add(new BlockPos(bx + lx, y, bz + lz));
                    }
                }
            }
        }
        long seed = ow.getSeed();
        Set<BlockPos> seen = new HashSet<>();
        int changed = 0;
        for (BlockPos base : bases) {
            if (seen.contains(base)) continue;
            double d = dist(base, spawn);
            boolean remove = data.treesGone || d >= GONE_AT;
            boolean leafless = remove || treeRoll(base, seed) < leaflessChance(d);
            List<BlockPos> logs = floodLogs(ow, base, seen);
            if (!leafless) continue;
            for (BlockPos leaf : floodLeaves(ow, logs)) changed += clearBlock(ow, leaf);
            if (remove) {
                for (BlockPos log : logs) changed += clearBlock(ow, log);
            }
        }
        for (BlockPos s : strays) {
            if (ow.isBlockLoaded(s) && isLeafy(ow.getBlockState(s))) changed += clearBlock(ow, s);
        }
        return changed;
    }

    private static int clearBlock(WorldServer ow, BlockPos pos) {
        int n = 0;
        BlockPos up = pos.up();
        if (ow.isBlockLoaded(up) && ow.getBlockState(up).getBlock() == Blocks.SNOW_LAYER) {
            ow.setBlockState(up, AIR, 2);
            n++;
        }
        if (ow.getBlockState(pos).getBlock() != Blocks.AIR) {
            ow.setBlockState(pos, AIR, 2);
            n++;
        }
        return n;
    }

    private static List<BlockPos> floodLogs(WorldServer ow, BlockPos base, Set<BlockPos> seen) {
        List<BlockPos> logs = new ArrayList<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        queue.add(base);
        seen.add(base);
        while (!queue.isEmpty() && logs.size() < 400) {
            BlockPos p = queue.poll();
            logs.add(p);
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = 0; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        if (dx == 0 && dy == 0 && dz == 0) continue;
                        BlockPos n = p.add(dx, dy, dz);
                        if (seen.contains(n)) continue;
                        if (Math.abs(n.getX() - base.getX()) > 12 || Math.abs(n.getZ() - base.getZ()) > 12) continue;
                        if (n.getY() > base.getY() + 40 || n.getY() > 255) continue;
                        if (!ow.isBlockLoaded(n) || !isLog(ow.getBlockState(n))) continue;
                        seen.add(n);
                        queue.add(n);
                    }
                }
            }
        }
        return logs;
    }

    private static List<BlockPos> floodLeaves(WorldServer ow, List<BlockPos> logs) {
        List<BlockPos> leaves = new ArrayList<>();
        Map<BlockPos, Integer> depth = new HashMap<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        for (BlockPos l : logs) {
            depth.put(l, 0);
            queue.add(l);
        }
        List<BlockPos> dirs = Arrays.asList(new BlockPos(1, 0, 0), new BlockPos(-1, 0, 0), new BlockPos(0, 1, 0),
                new BlockPos(0, -1, 0), new BlockPos(0, 0, 1), new BlockPos(0, 0, -1));
        while (!queue.isEmpty() && leaves.size() < 3000) {
            BlockPos p = queue.poll();
            int dp = depth.get(p);
            if (dp >= 6) continue;
            for (BlockPos dir : dirs) {
                BlockPos n = p.add(dir);
                if (depth.containsKey(n) || n.getY() < 1 || n.getY() > 255) continue;
                if (!ow.isBlockLoaded(n) || !isLeafy(ow.getBlockState(n))) continue;
                depth.put(n, dp + 1);
                leaves.add(n);
                queue.add(n);
            }
        }
        return leaves;
    }
}
