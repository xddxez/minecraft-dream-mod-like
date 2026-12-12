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
 * the lever-finder-5000, hunger that never drops, and the iron door scene.
 */
public final class MazeManager {
    /** 5 minutes. */
    public static final long FIVE_MINUTES = 6000L;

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
            if (d.getBoolean("inGame")) continue;

            long left = FIVE_MINUTES - (now - d.getLong("mazeStart"));
            if (left <= 0 && !d.getBoolean("starJoined")) {
                starJoins(maze, p, d, true);
            }

            if (d.getBoolean("starJoined") && now % 100 == 0 && MazeLayout.cellAt(p.posX, p.posZ) >= 0) {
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

            if (p.posX < MazeStructures.PAST_IRON_X && p.posY > 54 && p.posY < 64
                    && Math.abs(p.posZ - (MazeStructures.BRIDGE_Z + 0.5)) < 6) {
                RedLightGame.join(maze, p);
                continue;
            }

            if (now % 10 == 0) {
                int seconds = d.getBoolean("starJoined") ? -1 : (int) Math.max(0, (left + 19) / 20);
                TheQuiet.NET.sendTo(new HudMessage(seconds, finderWord(maze, p)), p);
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

    /** 0 very cold, 1 cold, 2 warm, 3 hot, 4 lava, -1 not holding it. */
    private static int finderWord(WorldServer maze, EntityPlayerMP p) {
        ItemStack main = p.getHeldItemMainhand(), off = p.getHeldItemOffhand();
        if (main.getItem() != ModItems.LEVER_FINDER && off.getItem() != ModItems.LEVER_FINDER) return -1;
        int blocks = MazeRuntime.blocksToLever(MazeLayout.get(maze.getSeed()), p.posX, p.posY, p.posZ);
        if (blocks < 0 || blocks >= 500) return 0;
        if (blocks >= 250) return 1;
        if (blocks >= 100) return 2;
        if (blocks >= 26) return 3;
        return 4;
    }

    // ---------- the lever ----------

    public static void onLever(WorldServer maze, BlockPos pos, QuietData data) {
        if (!pos.equals(MazeStructures.leverPos(maze.getSeed()))) return;
        if (data.leverPulled) return;
        MazeStructures.openIronDoor(maze);
        data.leverPulled = true;
        data.markDirty();
    }
}
