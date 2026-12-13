package com.thequiet.ai;

import com.thequiet.QuietConfig;
import com.thequiet.TheQuiet;
import com.thequiet.entity.EntitySeeker;
import com.thequiet.logic.Afterlife;
import com.thequiet.net.HudMessage;
import com.thequiet.util.QuietDamage;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.SoundEvents;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.WorldServer;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * Hide and seek, started by a "yes" on a sign. "" joins the game, a one-minute timer starts for everyone in the
 * overworld, and the being searches the caves for them. One touch kills, in any game mode. Against a player
 * flying in creative or spectator it flies straight at them, faster than they can fly. When the minute is up
 * (or nobody is left), it leaves the game.
 */
public final class HideAndSeek {
    /** Normal search speed and chase speed, in blocks per tick (a sprinting player does about 0.28). */
    private static final double SEARCH = 0.26, CHASE = 0.31;
    /** Against flying creative and spectator players: at least this fast (creative sprint-flying is about 1.08). */
    private static final double FLY_CHASE = 1.4;
    private static final double SEE_RANGE = 16.0;

    private static final Random RAND = new Random();
    private static UUID seekerId;
    private static long endTick;
    private static long nextGuess;
    private static Vec3d guess;
    private static boolean chasing;
    /** Each player's position last tick, to measure how fast they are flying. */
    private static final Map<UUID, Vec3d> LAST_POS = new HashMap<>();

    private HideAndSeek() {}

    public static boolean running() {
        return seekerId != null;
    }

    public static boolean isCurrent(Entity e) {
        return seekerId != null && seekerId.equals(e.getUniqueID());
    }

    public static void reset() {
        seekerId = null;
        guess = null;
        chasing = false;
        LAST_POS.clear();
    }

    /** Who it is looking for: everyone alive in the overworld, outside the afterlife. */
    private static List<EntityPlayerMP> hiders(WorldServer ow) {
        List<EntityPlayerMP> out = new ArrayList<>();
        for (EntityPlayer p : ow.playerEntities) {
            if (!(p instanceof EntityPlayerMP) || p.isDead || p.getHealth() <= 0) continue;
            if (Afterlife.isIn(p)) continue;
            out.add((EntityPlayerMP) p);
        }
        return out;
    }

    private static boolean flying(EntityPlayerMP p) {
        return p.isSpectator() || p.capabilities.isCreativeMode || p.capabilities.isFlying;
    }

    public static void start(WorldServer ow, @Nullable UUID author, BlockPos sign) {
        if (running()) return;
        List<EntityPlayerMP> hiders = hiders(ow);
        if (hiders.isEmpty()) return;
        EntityPlayerMP first = null;
        if (author != null) for (EntityPlayerMP p : hiders) if (p.getUniqueID().equals(author)) first = p;
        if (first == null) first = hiders.get(0);

        BlockPos spawn = caveSpot(ow, first.getPosition(), 40);
        EntitySeeker s = new EntitySeeker(ow);
        s.setLocationAndAngles(spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, RAND.nextFloat() * 360F, 0F);
        if (!ow.spawnEntity(s)) return;
        seekerId = s.getUniqueID();
        endTick = ow.getTotalWorldTime() + 20L * QuietConfig.hideSeekSeconds;
        nextGuess = 0;
        guess = null;
        chasing = false;
        LAST_POS.clear();

        TextComponentTranslation msg = new TextComponentTranslation("multiplayer.player.joined", "");
        msg.getStyle().setColor(TextFormatting.YELLOW);
        ow.getMinecraftServer().getPlayerList().sendMessage(msg);
        ow.playSound(null, spawn, SoundEvents.AMBIENT_CAVE, SoundCategory.AMBIENT, 2.0F, 0.5F);
        AiActions.LOG.info("Hide and seek started from the sign at {} {} {} ({} hiders, {} s)",
                sign.getX(), sign.getY(), sign.getZ(), hiders.size(), QuietConfig.hideSeekSeconds);
    }

    /** Every tick. */
    public static void tick(WorldServer ow) {
        if (!running()) return;
        long now = ow.getTotalWorldTime();
        Entity e = ow.getEntityFromUuid(seekerId);
        EntitySeeker s = e instanceof EntitySeeker && !e.isDead ? (EntitySeeker) e : null;
        List<EntityPlayerMP> hiders = hiders(ow);
        if (s == null || hiders.isEmpty() || now >= endTick) {
            end(ow, s);
            return;
        }

        // the minute, at the top of everyone's screen in the overworld
        if (now % 10 == 0) {
            int left = (int) ((endTick - now + 19) / 20);
            for (EntityPlayerMP p : hiders) TheQuiet.NET.sendTo(new HudMessage(HudMessage.GAME_TIMER, left, -1, false), p);
        }

        // the nearest hider
        EntityPlayerMP target = null;
        double best = Double.MAX_VALUE;
        for (EntityPlayerMP p : hiders) {
            double d = p.getDistanceSq(s);
            if (d < best) {
                best = d;
                target = p;
            }
        }
        if (target == null) return;

        // one touch
        for (EntityPlayerMP p : hiders) {
            if (p.getEntityBoundingBox().grow(0.4).intersects(s.getEntityBoundingBox())) {
                ow.playSound(null, p.getPosition(), SoundEvents.ENTITY_ENDERMEN_SCREAM, SoundCategory.HOSTILE, 1.5F, 0.4F);
                QuietDamage.killBySeeker(s, p);
                AiActions.LOG.info("Hide and seek: found {}", p.getName());
            }
        }

        Vec3d eye = new Vec3d(target.posX, target.posY + target.getEyeHeight() * 0.6, target.posZ);
        double dist = Math.sqrt(best);
        if (flying(target)) {
            // creative or spectator: straight at them, faster than they can fly
            Vec3d last = LAST_POS.get(target.getUniqueID());
            double their = last == null ? 0 : last.distanceTo(target.getPositionVector());
            s.steer(eye.x, eye.y, eye.z, Math.max(FLY_CHASE, their * 1.35 + 0.3));
            setChasing(ow, s, true);
        } else if (dist < SEE_RANGE && (dist < 6 || target.canEntityBeSeen(s) || s.getDistanceSq(target) < 100)) {
            s.steer(eye.x, eye.y, eye.z, CHASE);
            setChasing(ow, s, true);
        } else {
            // searching: a guess near them that gets closer the longer it looks
            if (guess == null || now >= nextGuess || guess.squareDistanceTo(s.getPositionVector()) < 4) {
                double total = 20.0 * QuietConfig.hideSeekSeconds;
                double spread = 4 + 20 * Math.max(0, (endTick - now) / total);
                BlockPos near = new BlockPos(target.posX + (RAND.nextDouble() - 0.5) * 2 * spread,
                        target.posY, target.posZ + (RAND.nextDouble() - 0.5) * 2 * spread);
                // in the caves it searches the caves; someone hiding up top gets searched for up top
                BlockPos g = ow.canSeeSky(target.getPosition()) ? near.up() : caveSpot(ow, near, 0);
                guess = new Vec3d(g.getX() + 0.5, g.getY() + 0.5, g.getZ() + 0.5);
                nextGuess = now + 60;
            }
            s.steer(guess.x, guess.y, guess.z, SEARCH);
            setChasing(ow, s, false);
        }
        for (EntityPlayerMP p : hiders) LAST_POS.put(p.getUniqueID(), p.getPositionVector());

        if (now % 80 == 0) {
            ow.playSound(null, s.getPosition(), SoundEvents.AMBIENT_CAVE, SoundCategory.AMBIENT, 1.5F,
                    0.5F + RAND.nextFloat() * 0.3F);
        }
    }

    private static void setChasing(WorldServer ow, EntitySeeker s, boolean now) {
        if (now && !chasing) {
            ow.playSound(null, s.getPosition(), SoundEvents.ENTITY_GHAST_SCREAM, SoundCategory.HOSTILE, 1.2F, 0.35F);
        }
        chasing = now;
    }

    private static void end(WorldServer ow, @Nullable EntitySeeker s) {
        if (s != null) s.setDead();
        reset();
        for (EntityPlayer p : ow.playerEntities) {
            if (p instanceof EntityPlayerMP) TheQuiet.NET.sendTo(new HudMessage(HudMessage.NONE, 0, -1, false), (EntityPlayerMP) p);
        }
        TextComponentTranslation msg = new TextComponentTranslation("multiplayer.player.left", "");
        msg.getStyle().setColor(TextFormatting.YELLOW);
        ow.getMinecraftServer().getPlayerList().sendMessage(msg);
        AiActions.LOG.info("Hide and seek ended");
    }

    /**
     * An air block in a cave, near a point `away` blocks from the centre (0 = near the centre itself).
     * Falls back to a spot in the stone below the centre; the being flies through stone anyway.
     */
    private static BlockPos caveSpot(WorldServer ow, BlockPos centre, int away) {
        for (int tries = 0; tries < 60; tries++) {
            double a = RAND.nextDouble() * Math.PI * 2;
            double r = away > 0 ? away + RAND.nextInt(11) - 5 : RAND.nextInt(6);
            int x = MathHelper.floor(centre.getX() + Math.cos(a) * r);
            int z = MathHelper.floor(centre.getZ() + Math.sin(a) * r);
            BlockPos column = new BlockPos(x, 0, z);
            if (!ow.isBlockLoaded(column)) continue;
            int surface = ow.getHeight(x, z);
            int top = Math.min(surface - 6, Math.max(centre.getY() + 6, 12));
            for (int y = top; y >= 6; y--) {
                BlockPos p = new BlockPos(x, y, z);
                if (ow.isAirBlock(p) && ow.isAirBlock(p.up()) && ow.getBlockState(p.down()).getMaterial() == Material.ROCK) {
                    return p;
                }
            }
        }
        int y = Math.max(6, Math.min(centre.getY() - 12, ow.getHeight(centre.getX(), centre.getZ()) - 8));
        return new BlockPos(centre.getX() + (away > 0 ? away : 0), y, centre.getZ());
    }
}
