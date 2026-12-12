package com.thequiet.logic;

import com.thequiet.QuietConfig;
import com.thequiet.entity.EntityGiantSteve;
import com.thequiet.entity.EntityRaceVillager;
import com.thequiet.util.PlayerData;
import com.thequiet.util.QuietDamage;
import com.thequiet.util.Teleport;
import com.thequiet.world.ChunkGeneratorPlank;
import com.thequiet.world.ModDimension;
import com.thequiet.world.MazeStructures;
import com.thequiet.world.QuietData;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.SoundEvents;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.play.server.SPacketSoundEffect;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * Feature 9: red light, green light down a 300-block hallway with 100 villagers.
 * It is rigged: 45 blocks from the end the giant runs at you.
 */
public final class RedLightGame {
    private enum Phase { GREEN, TURN_RED, RED, TURN_GREEN, RIGGED }

    private static final int VILLAGERS = 100;
    private static final int TURN_TICKS = 8;
    private static final float YAW_AWAY = -90F;   // facing +X, away from the players
    private static final float YAW_WATCH = 90F;   // facing -X, down the hallway
    private static final double START_X = MazeStructures.HALL_X0 + 0.5;
    private static final int Y = ChunkGeneratorPlank.FLOOR + 1;

    private static boolean active;
    private static Phase phase = Phase.GREEN;
    private static int timer;
    private static int phaseTick;
    private static UUID giantId;
    private static final List<UUID> villagerIds = new ArrayList<>();
    private static final Map<UUID, double[]> snapshots = new HashMap<>();
    private static final Random RAND = new Random();

    private RedLightGame() {}

    // ---------- joining ----------

    public static void join(WorldServer maze, EntityPlayerMP p) {
        NBTTagCompound d = PlayerData.get(p);
        d.setBoolean("inGame", true);
        d.setInteger("lives", 3);
        if (!active) setup(maze);
        toStart(p);
        p.sendStatusMessage(new TextComponentString("❤ ❤ ❤"), true);
    }

    private static void toStart(EntityPlayerMP p) {
        double z = (RAND.nextDouble() - 0.5) * 8;
        Teleport.to(p, ModDimension.id(), START_X, Y, z, YAW_AWAY);
        snapshots.remove(p.getUniqueID());
    }

    private static void setup(WorldServer maze) {
        QuietData data = QuietData.get(DimensionManager.getWorld(0));
        if (!data.hallwayBuilt) {
            MazeStructures.buildHallway(maze);
            data.hallwayBuilt = true;
            data.markDirty();
        }
        cleanup(maze);
        EntityGiantSteve giant = new EntityGiantSteve(maze);
        giant.setLocationAndAngles(MazeStructures.HALL_X1 - 4.5, Y, 0.5, YAW_AWAY, 0F);
        giant.face(YAW_AWAY);
        maze.spawnEntity(giant);
        giantId = giant.getUniqueID();
        resetCrowd(maze);
        active = true;
        startGreen();
    }

    private static void resetCrowd(WorldServer maze) {
        for (UUID id : villagerIds) {
            Entity e = maze.getEntityFromUuid(id);
            if (e != null) e.setDead();
        }
        villagerIds.clear();
        for (int i = 0; i < VILLAGERS; i++) {
            EntityRaceVillager v = new EntityRaceVillager(maze);
            double x = MazeStructures.HALL_X0 + 2.5 + (i / 10) * 1.2;
            double z = -5.5 + (i % 10) * 1.2 + (RAND.nextDouble() - 0.5) * 0.4;
            v.setLocationAndAngles(x, Y, z, YAW_AWAY, 0F);
            maze.spawnEntity(v);
            villagerIds.add(v.getUniqueID());
        }
    }

    private static void cleanup(WorldServer maze) {
        for (UUID id : villagerIds) {
            Entity e = maze.getEntityFromUuid(id);
            if (e != null) e.setDead();
        }
        villagerIds.clear();
        if (giantId != null) {
            Entity g = maze.getEntityFromUuid(giantId);
            if (g != null) g.setDead();
            giantId = null;
        }
        // Leftovers from before a restart.
        for (Entity e : new ArrayList<>(maze.loadedEntityList)) {
            if (e instanceof EntityRaceVillager || e instanceof EntityGiantSteve) e.setDead();
        }
        snapshots.clear();
        active = false;
    }

    // ---------- phases ----------

    private static void startGreen() {
        phase = Phase.GREEN;
        phaseTick = 0;
        timer = 40 + RAND.nextInt(110);
        for (EntityRaceVillager v : villagers()) {
            v.startDelay = RAND.nextInt(10);
        }
    }

    private static void startTurnRed() {
        phase = Phase.TURN_RED;
        phaseTick = 0;
        for (EntityRaceVillager v : villagers()) {
            // Most react in time. A few are too slow.
            v.reactDelay = RAND.nextInt(100) < 88 ? RAND.nextInt(7) : 7 + RAND.nextInt(18);
        }
    }

    private static List<EntityRaceVillager> villagers() {
        List<EntityRaceVillager> list = new ArrayList<>();
        WorldServer maze = DimensionManager.getWorld(ModDimension.id());
        if (maze == null) return list;
        for (UUID id : villagerIds) {
            Entity e = maze.getEntityFromUuid(id);
            if (e instanceof EntityRaceVillager && !e.isDead) list.add((EntityRaceVillager) e);
        }
        return list;
    }

    private static List<EntityPlayerMP> players(WorldServer maze) {
        List<EntityPlayerMP> list = new ArrayList<>();
        for (EntityPlayer ep : maze.playerEntities) {
            if (!(ep instanceof EntityPlayerMP) || ep.isDead) continue;
            NBTTagCompound d = PlayerData.get(ep);
            if (d.getBoolean("inGame") && !d.getBoolean("caged")
                    && ep.posX > MazeStructures.HALL_X0 - 3 && ep.posX < MazeStructures.HALL_X1 + 3) {
                list.add((EntityPlayerMP) ep);
            }
        }
        return list;
    }

    public static void tick(WorldServer maze) {
        // Players who were mid-game when the server stopped get put back at the start.
        for (EntityPlayer ep : maze.playerEntities) {
            if (ep instanceof EntityPlayerMP && !active && PlayerData.get(ep).getBoolean("inGame")
                    && !PlayerData.get(ep).getBoolean("caged") && !ep.isDead) {
                join(maze, (EntityPlayerMP) ep);
                return;
            }
        }
        if (!active) return;

        List<EntityPlayerMP> players = players(maze);
        if (players.isEmpty()) {
            cleanup(maze);
            return;
        }
        Entity ge = giantId == null ? null : maze.getEntityFromUuid(giantId);
        if (!(ge instanceof EntityGiantSteve)) {
            if (ge == null) return; // chunk still loading
            cleanup(maze);
            return;
        }
        EntityGiantSteve giant = (EntityGiantSteve) ge;
        List<EntityRaceVillager> crowd = villagers();

        // 45 blocks from the end, the game stops pretending.
        if (phase != Phase.RIGGED) {
            for (EntityPlayerMP p : players) {
                if (p.posX >= MazeStructures.HALL_X1 - 45) {
                    phase = Phase.RIGGED;
                    for (EntityRaceVillager v : crowd) v.setMode(EntityRaceVillager.Mode.FLEE);
                    break;
                }
            }
        }

        phaseTick++;
        switch (phase) {
            case GREEN:
                giant.face(YAW_AWAY);
                for (EntityRaceVillager v : crowd) {
                    if (phaseTick >= v.startDelay) v.setMode(EntityRaceVillager.Mode.FORWARD);
                    if (RAND.nextInt(400) == 0) v.hesitate(10 + RAND.nextInt(30));
                }
                if (--timer <= 0) startTurnRed();
                break;

            case TURN_RED: {
                float t = Math.min(1F, phaseTick / (float) TURN_TICKS);
                giant.face(YAW_AWAY + (YAW_WATCH - YAW_AWAY) * t);
                int watchFrom = TURN_TICKS + QuietConfig.redLightGraceTicks;
                for (EntityRaceVillager v : crowd) {
                    if (phaseTick >= v.reactDelay) v.setMode(EntityRaceVillager.Mode.STOP);
                    else if (phaseTick >= watchFrom && v.isMoving()) {
                        v.eliminate(); // caught: turns black
                    }
                }
                if (phaseTick >= watchFrom) {
                    for (EntityRaceVillager v : crowd) {
                        if (v.isMoving()) v.eliminate();
                    }
                    for (EntityPlayerMP p : players) {
                        snapshots.put(p.getUniqueID(), new double[]{p.posX, p.posY, p.posZ, p.rotationYaw, p.rotationPitch});
                    }
                    phase = Phase.RED;
                    phaseTick = 0;
                    timer = 40 + RAND.nextInt(70);
                }
                break;
            }

            case RED:
                giant.face(YAW_WATCH);
                for (EntityRaceVillager v : crowd) v.setMode(EntityRaceVillager.Mode.STOP);
                for (EntityPlayerMP p : players) {
                    double[] s = snapshots.get(p.getUniqueID());
                    if (s == null) continue;
                    double dx = p.posX - s[0], dz = p.posZ - s[2], dy = p.posY - s[1];
                    boolean moved = dx * dx + dz * dz > 0.0064 || Math.abs(dy) > 0.3
                            || Math.abs(MathHelper.wrapDegrees(p.rotationYaw - (float) s[3])) > 2.5F
                            || Math.abs(p.rotationPitch - (float) s[4]) > 2.5F;
                    if (moved) {
                        caught(maze, p);
                        return;
                    }
                }
                if (--timer <= 0) {
                    phase = Phase.TURN_GREEN;
                    phaseTick = 0;
                    snapshots.clear();
                }
                break;

            case TURN_GREEN: {
                float t = Math.min(1F, phaseTick / (float) TURN_TICKS);
                giant.face(YAW_WATCH + (YAW_AWAY - YAW_WATCH) * t);
                if (phaseTick >= TURN_TICKS) startGreen();
                break;
            }

            case RIGGED: {
                EntityPlayerMP target = null;
                double best = Double.MAX_VALUE;
                for (EntityPlayerMP p : players) {
                    double dd = giant.getDistanceSq(p);
                    if (dd < best) { best = dd; target = p; }
                }
                if (target == null) break;
                double dx = target.posX - giant.posX, dz = target.posZ - giant.posZ;
                double len = Math.sqrt(dx * dx + dz * dz);
                giant.face((float) (MathHelper.atan2(dz, dx) * (180D / Math.PI)) - 90F);
                if (len > 0.001) {
                    double step = Math.min(QuietConfig.giantSpeed, len);
                    giant.setPosition(giant.posX + dx / len * step, giant.posY, giant.posZ + dz / len * step);
                }
                for (EntityRaceVillager v : crowd) v.setMode(EntityRaceVillager.Mode.FLEE);
                if (len < 3.2) {
                    QuietDamage.killInDimension(target); // one hit, straight to the cage
                }
                break;
            }
        }

        // Unreachable in practice: the end of the hallway leads home.
        for (EntityPlayerMP p : players) {
            if (p.posX >= MazeStructures.HALL_X1 - 1) {
                win(p);
            }
        }
    }

    private static void caught(WorldServer maze, EntityPlayerMP p) {
        NBTTagCompound d = PlayerData.get(p);
        int lives = d.getInteger("lives") - 1;
        d.setInteger("lives", lives);
        p.connection.sendPacket(new SPacketSoundEffect(SoundEvents.ENTITY_ELDER_GUARDIAN_CURSE,
                SoundCategory.HOSTILE, p.posX, p.posY, p.posZ, 1.0F, 0.6F));
        if (lives <= 0) {
            QuietDamage.killInDimension(p);
            return;
        }
        StringBuilder hearts = new StringBuilder();
        for (int i = 0; i < lives; i++) hearts.append("❤ ");
        p.sendStatusMessage(new TextComponentString(hearts.toString().trim()), true);
        // Back to the beginning, everyone resets.
        for (EntityPlayerMP other : players(maze)) toStart(other);
        resetCrowd(maze);
        Entity g = giantId == null ? null : maze.getEntityFromUuid(giantId);
        if (g instanceof EntityGiantSteve) ((EntityGiantSteve) g).face(YAW_AWAY);
        startGreen();
    }

    private static void win(EntityPlayerMP p) {
        NBTTagCompound d = PlayerData.get(p);
        d.setBoolean("inGame", false);
        d.setBoolean("inMaze", false);
        net.minecraft.util.math.BlockPos spawn = p.getServer().getWorld(0).getSpawnPoint();
        Teleport.to(p, 0, spawn.getX() + 0.5, p.getServer().getWorld(0).getTopSolidOrLiquidBlock(spawn).getY(),
                spawn.getZ() + 0.5, 0F);
        p.setGameType(GameType.SURVIVAL);
    }

    /** Called when a player in the game dies (lives ran out, or the giant). */
    public static void onDeath(EntityPlayer p) {
        PlayerData.get(p).setBoolean("inGame", false);
        snapshots.remove(p.getUniqueID());
    }
}
