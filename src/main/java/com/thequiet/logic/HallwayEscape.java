package com.thequiet.logic;

import com.thequiet.entity.EntityStar;
import com.thequiet.util.PlayerData;
import com.thequiet.util.Teleport;
import com.thequiet.world.MazeStructures;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.play.server.SPacketPlayerPosLook;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;

import java.util.EnumSet;

/**
 * The cobblestone hallway past the iron door.
 *
 * You arrive with nothing. The dark oak door at the far end never gets closer while you look at it:
 * walk towards it and you are quietly moved back by one torch gap, so you stay near the start.
 * The way out is to turn around, face the wall behind you and walk backwards.
 * Switch to second or third person and "*" comes running from the far end.
 * Reaching the door takes you home to the overworld.
 */
public final class HallwayEscape {
    private HallwayEscape() {}

    /** True if the player looks back towards the iron door (east), within 60 degrees. */
    private static boolean facingAway(EntityPlayer p) {
        double lookX = -MathHelper.sin(p.rotationYaw * 0.017453292F);
        return lookX > 0.5;
    }

    /** Called every tick for players in the plank dimension; returns true if the hallway handled them. */
    public static boolean tick(WorldServer maze, EntityPlayerMP p, NBTTagCompound d) {
        boolean inside = MazeStructures.inHallway(p.posX, p.posY, p.posZ);
        if (!inside) {
            if (d.getBoolean("inHall") && p.posX > MazeStructures.PAST_IRON_X) {
                d.setBoolean("inHall", false); // walked back out through the iron door
            }
            return d.getBoolean("inHall");
        }
        if (!d.getBoolean("inHall")) enter(p, d);

        if (p.posX <= MazeStructures.HALL_DOOR_X + 1.35) {
            win(maze, p, d);
            return true;
        }

        double anchor = d.getDouble("hallAnchor");
        if (facingAway(p)) {
            d.setDouble("hallAnchor", Math.min(MazeStructures.HALL_ANCHOR, p.posX));
        } else if (p.posX < anchor - MazeStructures.HALL_LOOP) {
            // One torch gap back. Everything looks the same, so it feels like you never moved.
            p.connection.setPlayerLocation(MazeStructures.HALL_LOOP, 0, 0, 0F, 0F,
                    EnumSet.allOf(SPacketPlayerPosLook.EnumFlags.class));
        }
        return true;
    }

    private static void enter(EntityPlayerMP p, NBTTagCompound d) {
        d.setBoolean("inHall", true);
        d.setDouble("hallAnchor", MazeStructures.HALL_ANCHOR);
        p.inventory.clear(); // stripped of everything, armour included
        p.inventoryContainer.detectAndSendChanges();
    }

    /** The player switched to second or third person (sent by their client). */
    public static void onThirdPerson(EntityPlayerMP p) {
        NBTTagCompound d = PlayerData.get(p);
        if (!d.getBoolean("inHall") || d.getBoolean("hallStar") || p.isDead) return;
        if (!MazeStructures.inHallway(p.posX, p.posY, p.posZ)) return;
        WorldServer w = p.getServerWorld();
        d.setBoolean("hallStar", true);
        EntityStar star = new EntityStar(w);
        star.setTarget(p);
        star.startHall(p);
        d.setUniqueId("hallStarId", star.getUniqueID());
        w.spawnEntity(star);
    }

    private static void removeStar(WorldServer w, NBTTagCompound d) {
        if (!d.hasUniqueId("hallStarId")) return;
        Entity e = w.getEntityFromUuid(d.getUniqueId("hallStarId"));
        if (e != null) e.setDead();
        d.removeTag("hallStarIdMost");
        d.removeTag("hallStarIdLeast");
    }

    private static void clear(NBTTagCompound d) {
        d.setBoolean("inHall", false);
        d.setBoolean("hallStar", false);
        d.removeTag("hallAnchor");
    }

    /** Through the dark oak door: home to the overworld. */
    private static void win(WorldServer maze, EntityPlayerMP p, NBTTagCompound d) {
        removeStar(maze, d);
        EntityStar mazeStar = MazeManager.findStar(maze, d);
        if (mazeStar != null) mazeStar.setDead();
        clear(d);
        d.setBoolean("inMaze", false);
        d.removeTag("escapeStart");
        d.setBoolean("escaped", false);
        WorldServer ow = DimensionManager.getWorld(0);
        BlockPos spawn = ow.getSpawnPoint();
        Teleport.to(p, 0, spawn.getX() + 0.5, ow.getTopSolidOrLiquidBlock(spawn).getY(), spawn.getZ() + 0.5, 0F);
        p.setGameType(GameType.SURVIVAL);
        Afterlife.start(p); // the trees start dying from here
    }

    /** Called when a player dies in the plank dimension. */
    public static void onDeath(EntityPlayer p) {
        NBTTagCompound d = PlayerData.get(p);
        if (p.world instanceof WorldServer) removeStar((WorldServer) p.world, d);
        clear(d);
    }
}
