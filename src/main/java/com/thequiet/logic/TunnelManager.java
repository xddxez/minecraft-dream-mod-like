package com.thequiet.logic;

import com.thequiet.QuietConfig;
import com.thequiet.ai.AiDirector;
import com.thequiet.util.PlayerData;
import com.thequiet.util.Visibility;
import com.thequiet.world.QuietData;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.SoundEvents;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.play.server.SPacketSoundEffect;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Features 1 and 2: tunnels refill behind you when you are not looking, and the squeeze.
 */
public final class TunnelManager {
    /** Blocks that were refilled recently, per player, used to detect retracing toward the exit. */
    private static final Map<UUID, Deque<BlockPos>> RECENT = new HashMap<>();
    private static final int BUDGET = 48;
    /** Refilled blocks broken this tick: their drops are thrown away (see onDrops). */
    private static final java.util.Set<Long> NO_DROPS = new java.util.HashSet<>();

    private TunnelManager() {}

    /**
     * Returns true if the block was one the caves put back: it then gives no items and no XP,
     * so mining the same ore over and over gets you nothing.
     */
    public static boolean onBreak(WorldServer world, EntityPlayer player, BlockPos pos, IBlockState state) {
        if (world.provider.getDimension() != 0) return false;
        QuietData data0 = QuietData.get(world);
        boolean wasRefilled = data0.refilled.remove(pos.toLong());
        if (wasRefilled) {
            data0.markDirty();
            NO_DROPS.add(pos.toLong());
        }
        record(world, player, pos, state);
        return wasRefilled;
    }

    /** Called from the drops event: true if this block's drops should vanish. */
    public static boolean takeNoDrops(BlockPos pos) {
        return NO_DROPS.remove(pos.toLong());
    }

    /** Clears leftovers once a tick, in case a block broke without a drops event. */
    public static void clearNoDrops() {
        NO_DROPS.clear();
    }

    /** A player put a block here: it is theirs now, not a refilled one. */
    public static void onPlace(World world, BlockPos pos) {
        if (world.provider.getDimension() != 0) return;
        World ow = DimensionManager.getWorld(0);
        if (ow == null) return;
        QuietData data = QuietData.get(ow);
        boolean a = data.refilled.remove(pos.toLong());
        boolean b = data.tunnels.remove(pos.toLong()) != null;
        if (a || b) data.markDirty();
    }

    private static void record(WorldServer world, EntityPlayer player, BlockPos pos, IBlockState state) {
        if (player.isSpectator()) return;
        if (QuietData.day(world) < 2 || pos.getY() > QuietConfig.caveLevel) return;
        if (!state.isFullCube() || !state.getMaterial().isSolid() || state.getBlock().hasTileEntity(state)) return;
        QuietData data = QuietData.get(world);
        data.tunnels.put(pos.toLong(), new QuietData.TunnelRec(Block.getStateId(state), player.getUniqueID()));
        data.markDirty();
        NBTTagCompound d = PlayerData.get(player);
        d.setInteger("lbx", pos.getX());
        d.setInteger("lby", pos.getY());
        d.setInteger("lbz", pos.getZ());
        d.setBoolean("hasLast", true);
    }

    private static BlockPos lastBreak(NBTTagCompound d) {
        return new BlockPos(d.getInteger("lbx"), d.getInteger("lby"), d.getInteger("lbz"));
    }

    public static void tick(WorldServer world, QuietData data, int day) {
        if (day < 2) return;
        if (AiDirector.enabled()) return; // DeepSeek runs the caves instead
        long time = world.getTotalWorldTime();

        Map<UUID, BlockPos> anchors = new HashMap<>();
        Map<UUID, Integer> safe = new HashMap<>();

        for (EntityPlayer ep : world.playerEntities) {
            if (!(ep instanceof EntityPlayerMP)) continue;
            EntityPlayerMP p = (EntityPlayerMP) ep;
            NBTTagCompound d = PlayerData.get(p);
            if (!d.getBoolean("hasLast")) continue;
            if (!d.hasKey("safe")) d.setInteger("safe", QuietConfig.safeDistance);

            BlockPos feet = new BlockPos(p);
            // Back on the surface: the squeeze lets go.
            if (feet.getY() > QuietConfig.caveLevel && world.canSeeSky(feet.up())) {
                d.setBoolean("squeeze", false);
                d.setInteger("safe", QuietConfig.safeDistance);
            }

            boolean squeezing = d.getBoolean("squeeze");
            BlockPos last = lastBreak(d);

            if (!squeezing) {
                // Retracing toward the exit and getting close to a sealed part.
                if (p.getDistanceSq(last) >= 100) {
                    Deque<BlockPos> recent = RECENT.get(p.getUniqueID());
                    if (recent != null) {
                        for (BlockPos r : recent) {
                            if (p.getDistanceSq(r) <= 100) {
                                d.setBoolean("squeeze", true);
                                squeezing = true;
                                p.connection.sendPacket(new SPacketSoundEffect(SoundEvents.AMBIENT_CAVE,
                                        SoundCategory.AMBIENT, p.posX, p.posY, p.posZ, 1.0F, 0.8F));
                                break;
                            }
                        }
                    }
                }
            } else if (time % Math.max(1, QuietConfig.squeezeShrinkTicks) == 0) {
                int s = d.getInteger("safe");
                if (s > QuietConfig.minSqueezeDistance) d.setInteger("safe", s - 1);
            }

            // During the squeeze both sides close in around the player.
            anchors.put(p.getUniqueID(), squeezing ? feet : last);
            safe.put(p.getUniqueID(), d.getInteger("safe"));
        }

        if (time % 5 != 0 || anchors.isEmpty() || data.tunnels.isEmpty()) return;

        // Find holes beyond the safe distance, farthest first.
        List<long[]> candidates = new ArrayList<>();
        for (Map.Entry<Long, QuietData.TunnelRec> e : data.tunnels.entrySet()) {
            UUID owner = e.getValue().owner;
            BlockPos anchor = anchors.get(owner);
            if (anchor == null) continue;
            BlockPos pos = BlockPos.fromLong(e.getKey());
            double dist = Math.sqrt(pos.distanceSq(anchor));
            if (dist > safe.get(owner)) {
                candidates.add(new long[]{e.getKey(), (long) (dist * 100)});
            }
        }
        candidates.sort((a, b) -> Long.compare(b[1], a[1]));

        int checked = 0;
        boolean changed = false;
        for (long[] c : candidates) {
            if (checked++ >= BUDGET) break;
            BlockPos pos = BlockPos.fromLong(c[0]);
            QuietData.TunnelRec rec = data.tunnels.get(c[0]);
            if (!world.isBlockLoaded(pos)) continue;

            IBlockState cur = world.getBlockState(pos);
            boolean open = cur.getBlock().isAir(cur, world, pos) || cur.getBlock() == Blocks.TORCH
                    || cur.getMaterial().isReplaceable();
            if (!open) { // something was built there; forget it
                data.tunnels.remove(c[0]);
                changed = true;
                continue;
            }
            if (!world.getEntitiesWithinAABB(EntityPlayer.class, new AxisAlignedBB(pos)).isEmpty()) continue;
            if (Visibility.canAnyPlayerSee(world, pos)) continue;

            // Instantly put back what was there.
            world.setBlockState(pos, Block.getStateById(rec.stateId), 3);
            data.tunnels.remove(c[0]);
            data.addRefilled(c[0]);
            changed = true;
            Deque<BlockPos> recent = RECENT.computeIfAbsent(rec.owner, k -> new ArrayDeque<>());
            recent.addFirst(pos);
            while (recent.size() > 96) recent.removeLast();
        }
        if (changed) data.markDirty();
    }

    public static void reset(EntityPlayer p) {
        RECENT.remove(p.getUniqueID());
        NBTTagCompound d = PlayerData.get(p);
        d.setBoolean("squeeze", false);
        d.setInteger("safe", QuietConfig.safeDistance);
    }
}
