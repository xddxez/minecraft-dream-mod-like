package com.thequiet.logic;

import com.thequiet.TheQuiet;
import com.thequiet.entity.EntityStar;
import com.thequiet.init.ModItems;
import com.thequiet.net.HudMessage;
import com.thequiet.util.PlayerData;
import com.thequiet.world.MazeLayout;
import com.thequiet.world.MazeStructures;
import com.thequiet.world.QuietData;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;

import java.util.ArrayList;
import java.util.UUID;

/**
 * The plank dimension, player by player: the 5:00 timer, "*" joining when it runs out,
 * the lever-finder-5000, hunger that never drops, the run for the exit after the lever
 * (30-second timer, then the "*" tracker), the iron door scene and the cobblestone hallway.
 */
public final class MazeManager {
    /** 5 minutes. */
    public static final long FIVE_MINUTES = 6000L;
    /** The white (then red) timer after the lever: 30 seconds. */
    public static final long ESCAPE_TICKS = 600L;
    /** Tracker: 500 to 350 slowly, 350 to 150 fast, 150 to 0 very fast. Times in ticks from the end of the 30 seconds. */
    private static final long[] TRACK_T = {0, 700, 1000, 1120};
    private static final int[] TRACK_B = {500, 350, 150, 0};

    private MazeManager() {}

    public static void tick(WorldServer maze, long now) {
        MazeRuntime.tick(maze, now);
        for (EntityPlayer ep : new ArrayList<>(maze.playerEntities)) {
            if (!(ep instanceof EntityPlayerMP) || ep.isDead) continue;
            EntityPlayerMP p = (EntityPlayerMP) ep;
            NBTTagCompound d = PlayerData.get(p);
            if (d.getBoolean("caged")) continue;

            if (!d.getBoolean("inMaze")) {
                d.setBoolean("inMaze", true);
                d.setLong("mazeStart", now);
                d.setInteger("mazeFood", Math.max(p.getFoodStats().getFoodLevel(), 6));
            }
            boolean cheats = d.getBoolean("cheats");
            if (!cheats && p.interactionManager.getGameType() != GameType.ADVENTURE) {
                p.setGameType(GameType.ADVENTURE); // no creative here
            }
            holdHunger(p, d);
            if (HallwayEscape.tick(maze, p, d)) {
                if (now % 10 == 0) TheQuiet.NET.sendTo(new HudMessage(HudMessage.NONE, 0, -1, false), p);
                continue;
            }

            long left = FIVE_MINUTES - (now - d.getLong("mazeStart"));
            if (left <= 0 && !d.getBoolean("starJoined")) {
                starJoins(maze, p, d, true);
            }

            // After the lever: get out through the exit door before "*" gets to you.
            int hudMode = d.getBoolean("starJoined") ? HudMessage.NONE : HudMessage.MAZE_TIMER;
            int hudValue = (int) Math.max(0, (left + 19) / 20);
            boolean outline = false;
            if (d.hasKey("escapeStart") && !d.getBoolean("escaped")) {
                if (p.posX < -MazeLayout.R - 0.3) {
                    escaped(maze, d); // through the exit door
                } else {
                    outline = true;
                    long t = now - d.getLong("escapeStart");
                    if (t < ESCAPE_TICKS) {
                        hudMode = HudMessage.ESCAPE_TIMER;
                        hudValue = (int) ((ESCAPE_TICKS - t + 19) / 20);
                    } else {
                        if (!d.getBoolean("starJoined")) starJoins(maze, p, d, false);
                        int blocks = trackerBlocks(t - ESCAPE_TICKS);
                        hudMode = HudMessage.TRACKER;
                        hudValue = blocks;
                        if (blocks <= 0 && !d.getBoolean("rushing")) {
                            d.setBoolean("rushing", true);
                            EntityStar star = findStar(maze, d);
                            if (star == null) star = spawnStar(maze, p, d, false);
                            if (star != null) star.startRush(p);
                        }
                    }
                }
            }

            if (d.getBoolean("starJoined") && !d.getBoolean("rushing") && now % 100 == 0
                    && MazeLayout.cellAt(p.posX, p.posZ) >= 0) {
                if (findStar(maze, d) == null) spawnStar(maze, p, d, true);
            }

            BlockPos door = MazeStructures.IRON_DOOR;
            if (!d.getBoolean("sceneDone")
                    && p.getDistanceSq(door.getX() + 0.5, door.getY(), door.getZ() + 0.5) < 81) {
                d.setBoolean("sceneDone", true);
                if (!d.getBoolean("starJoined")) starJoins(maze, p, d, false);
                EntityStar star = findStar(maze, d);
                if (star == null) star = spawnStar(maze, p, d, false);
                if (star != null) star.startScene(p);
            }

            if (now % 10 == 0) {
                TheQuiet.NET.sendTo(new HudMessage(hudMode, hudValue, finderWord(maze, p), outline), p);
            }
        }
    }

    /** Hunger never drops while you are in the planks. */
    private static void holdHunger(EntityPlayerMP p, NBTTagCompound d) {
        int keep = d.hasKey("mazeFood") ? d.getInteger("mazeFood") : 20;
        if (p.getFoodStats().getFoodLevel() < keep) p.getFoodStats().setFoodLevel(keep);
    }

    // ---------- "*" ----------

    /** "* joined the game", in the same yellow line as a real player joining. */
    private static void starJoins(WorldServer maze, EntityPlayerMP p, NBTTagCompound d, boolean spawn) {
        d.setBoolean("starJoined", true);
        TextComponentTranslation msg = new TextComponentTranslation("multiplayer.player.joined", "*");
        msg.getStyle().setColor(TextFormatting.YELLOW);
        maze.getMinecraftServer().getPlayerList().sendMessage(msg);
        if (spawn && findStar(maze, d) == null && MazeLayout.cellAt(p.posX, p.posZ) >= 0) spawnStar(maze, p, d, true);
    }

    public static EntityStar findStar(WorldServer maze, NBTTagCompound d) {
        if (!d.hasUniqueId("starId")) return null;
        Entity e = maze.getEntityFromUuid(d.getUniqueId("starId"));
        return e instanceof EntityStar && !e.isDead ? (EntityStar) e : null;
    }

    private static EntityStar spawnStar(WorldServer maze, EntityPlayerMP p, NBTTagCompound d, boolean placeInMaze) {
        EntityStar star = new EntityStar(maze);
        star.setTarget(p);
        if (placeInMaze) {
            if (!star.farAway(p, 12, 16)) return null;
        } else {
            BlockPos s = MazeStructures.STAR_SPAWN;
            star.setLocationAndAngles(s.getX() + 0.5, s.getY(), s.getZ() + 0.5, 90F, 0F);
        }
        UUID id = star.getUniqueID();
        d.setUniqueId("starId", id);
        maze.spawnEntity(star);
        return star;
    }

    /** True when an entity is the one "*" that belongs to its player (duplicates from old chunks are not). */
    public static boolean isCurrentStar(WorldServer maze, EntityStar star) {
        UUID t = star.getTarget();
        EntityPlayer p = t == null ? null : maze.getPlayerEntityByUUID(t);
        if (p == null) return false;
        NBTTagCompound d = PlayerData.get(p);
        return d.hasUniqueId("starId") && d.getUniqueId("starId").equals(star.getUniqueID());
    }

    // ---------- lever-finder-5000 ----------

    /**
     * 0 very cold, 1 cold, 2 warm, 3 hot, 4 lava, -1 not holding it.
     * Walking distance to the lever; after the lever, to the exit door.
     * The bands are scaled down with the smaller maze: 200+, 120-199, 60-119, 20-59, 1-19 blocks.
     */
    private static int finderWord(WorldServer maze, EntityPlayerMP p) {
        ItemStack main = p.getHeldItemMainhand(), off = p.getHeldItemOffhand();
        if (main.getItem() != ModItems.LEVER_FINDER && off.getItem() != ModItems.LEVER_FINDER) return -1;
        MazeLayout layout = MazeLayout.get(maze.getSeed());
        int blocks = MazeRuntime.escaping(p)
                ? MazeRuntime.blocksToExit(layout, p.posX, p.posY, p.posZ)
                : MazeRuntime.blocksToLever(layout, p.posX, p.posY, p.posZ);
        if (blocks < 0 || blocks >= 200) return 0;
        if (blocks >= 120) return 1;
        if (blocks >= 60) return 2;
        if (blocks >= 20) return 3;
        return 4;
    }

    /** The number on the tracker, `t` ticks after the 30 seconds ran out. */
    static int trackerBlocks(long t) {
        if (t <= 0) return TRACK_B[0];
        for (int k = 1; k < TRACK_T.length; k++) {
            if (t < TRACK_T[k]) {
                double f = (t - TRACK_T[k - 1]) / (double) (TRACK_T[k] - TRACK_T[k - 1]);
                return (int) Math.ceil(TRACK_B[k - 1] + (TRACK_B[k] - TRACK_B[k - 1]) * f);
            }
        }
        return 0;
    }

    /** Made it out of the maze in time: the timer and outline go, and a rushing "*" gives up. */
    private static void escaped(WorldServer maze, NBTTagCompound d) {
        d.setBoolean("escaped", true);
        if (d.getBoolean("rushing")) {
            EntityStar star = findStar(maze, d);
            if (star != null) star.setDead();
            d.setBoolean("rushing", false);
        }
    }

    // ---------- the lever ----------

    public static void onLever(WorldServer maze, BlockPos pos, QuietData data) {
        if (!pos.equals(MazeStructures.leverPos(maze.getSeed()))) return;
        if (data.leverPulled) return;
        MazeStructures.openIronDoor(maze);
        data.leverPulled = true;
        data.markDirty();
        // Everyone still in the maze now has 30 seconds, then the tracker.
        long now = maze.getMinecraftServer().getWorld(0).getTotalWorldTime();
        for (EntityPlayerMP p : MazeRuntime.mazePlayers(maze)) {
            NBTTagCompound d = PlayerData.get(p);
            d.setLong("escapeStart", now);
            d.setBoolean("escaped", false);
            d.setBoolean("rushing", false);
        }
    }
}
