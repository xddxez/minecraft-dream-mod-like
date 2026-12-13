package com.thequiet.entity;

import com.thequiet.QuietConfig;
import com.thequiet.logic.MazeRuntime;
import com.thequiet.util.QuietDamage;
import com.thequiet.util.Visibility;
import com.thequiet.world.MazeLayout;
import com.thequiet.world.MazeStructures;
import net.minecraft.block.Block;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.EntityAIOpenDoor;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.SoundEvents;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.pathfinding.PathNavigateGround;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import java.util.UUID;

/**
 * "*": looks like a player in an all-black skin. Walks slowly towards you through the maze,
 * opening and closing doors. Every 30 seconds he runs for 10 seconds and the lights die.
 * Hide in a closet with the iron door shut and he gives up and goes far away.
 * He never says anything, except at the iron door at the end of the bridge.
 * When the escape tracker reaches 0 he comes straight for you through the walls, and in the
 * cobblestone hallway he runs at you if you look away from first person.
 */
public class EntityStar extends EntityQuietBase {
    public static final int CHASE = 0, SEARCH = 1, LEAVE = 2, SCENE = 3, RUSH = 4, HALL = 5;
    /** Blocks per tick when the tracker hits 0 (a sprinting player is about 0.28). */
    private static final double RUSH_STEP = 0.42;
    /** Blocks per tick down the cobblestone hallway: angry-enderman fast. */
    private static final double HALL_STEP = 0.45;
    private static final int BOOST_EVERY = 600, BOOST_FOR = 200;

    private UUID target;
    private int mode = CHASE;
    private int modeTimer;
    private int life;
    private boolean boosting;
    private BlockPos hideSpot;
    private int sceneTimer;
    private double lastX, lastZ;
    private int stuckTimer;

    public EntityStar(World world) {
        super(world);
        setSize(0.6F, 1.8F);
        setCustomNameTag("*");
        setAlwaysRenderNameTag(true);
        stepHeight = 1.0F;
        if (getNavigator() instanceof PathNavigateGround) {
            PathNavigateGround nav = (PathNavigateGround) getNavigator();
            nav.setBreakDoors(true); // lets the path go through wooden doors (he opens them, never breaks them)
            nav.setEnterDoors(true);
        }
    }

    @Override
    protected void initEntityAI() {
        tasks.addTask(1, new EntityAIOpenDoor(this, true));
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(QuietConfig.starWalkSpeed);
        getEntityAttribute(SharedMonsterAttributes.FOLLOW_RANGE).setBaseValue(48.0D);
    }

    public void setTarget(EntityPlayer p) {
        target = p.getUniqueID();
    }

    public UUID getTarget() {
        return target;
    }

    public boolean isBoosting() {
        return boosting;
    }

    // ---------------------------------------------------------------------

    /** Wooden footsteps; much louder while he runs. Players hear them fade with distance. */
    @Override
    protected void playStepSound(BlockPos pos, Block block) {
        float volume = boosting ? 1.6F : 0.45F;
        playSound(SoundEvents.BLOCK_WOOD_STEP, volume, 0.85F + rand.nextFloat() * 0.2F);
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (mode == SCENE || mode == RUSH || mode == HALL) {
            renderYawOffset = rotationYaw;
            rotationYawHead = rotationYaw;
        }
    }

    @Override
    protected void updateAITasks() {
        EntityPlayer p = target == null ? null : world.getPlayerEntityByUUID(target);
        if (p == null || p.isDead || p.world != world) {
            setDead();
            return;
        }
        if (mode == HALL) {
            if (!MazeStructures.inHallway(p.posX, p.posY, p.posZ)) {
                setDead();
                return;
            }
            rush(p, HALL_STEP, SoundEvents.BLOCK_STONE_STEP);
            return;
        }
        if (p.posX < MazeStructures.PAST_IRON_X) {
            setDead();
            return;
        }
        if (mode == SCENE) {
            scene(p);
            return;
        }
        if (mode == RUSH) {
            rush(p, RUSH_STEP, SoundEvents.BLOCK_WOOD_STEP);
            return;
        }
        life++;
        boolean boostNow = life >= BOOST_EVERY && life % BOOST_EVERY < BOOST_FOR;
        if (boostNow && !boosting && world instanceof WorldServer) {
            MazeRuntime.startBlackout((WorldServer) world, world.getTotalWorldTime());
        }
        boosting = boostNow;
        getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED)
                .setBaseValue(boosting ? QuietConfig.starBoostSpeed : QuietConfig.starWalkSpeed);

        boolean hiding = MazeRuntime.isHiding(p);
        if (!hiding && getEntityBoundingBox().grow(0.2).intersects(p.getEntityBoundingBox())) {
            QuietDamage.killInDimension(p);
            setDead();
            return;
        }

        modeTimer++;
        switch (mode) {
            case CHASE:
                if (hiding && getDistanceSq(p) < 40 * 40) {
                    setMode(SEARCH);
                    hideSpot = new BlockPos(p);
                    break;
                }
                chase(p);
                break;
            case SEARCH:
                if (!hiding) {
                    setMode(CHASE);
                    break;
                }
                if (modeTimer % 40 == 1 && hideSpot != null) {
                    double a = rand.nextDouble() * Math.PI * 2;
                    double r = 2.5 + rand.nextDouble() * 2.5;
                    getNavigator().tryMoveToXYZ(hideSpot.getX() + 0.5 + Math.cos(a) * r, hideSpot.getY(),
                            hideSpot.getZ() + 0.5 + Math.sin(a) * r, 1.0D);
                }
                if (modeTimer > 160) setMode(LEAVE);
                break;
            case LEAVE:
                if (modeTimer == 1) walkAway(p);
                if (modeTimer > 100) {
                    farAway(p, 28, 32); // about 150 blocks of maze between you
                    setMode(CHASE);
                }
                break;
            default:
                setMode(CHASE);
        }
    }

    private void setMode(int m) {
        mode = m;
        modeTimer = 0;
        getNavigator().clearPath();
    }

    private MazeLayout layout() {
        return MazeLayout.get(world.getSeed());
    }

    private boolean seenBy(EntityPlayer p) {
        return Visibility.canSee(world, p, new BlockPos(posX, posY + 1, posZ));
    }

    private void chase(EntityPlayer p) {
        MazeLayout layout = layout();
        int pc = MazeLayout.cellAt(p.posX, p.posZ);
        int me = MazeLayout.cellAt(posX, posZ);
        if (pc < 0) return;
        int[] dist = MazeRuntime.distancesTo(layout, pc);
        if (me < 0 || dist[me] < 0) {
            if (!seenBy(p)) farAway(p, 18, 24);
            return;
        }
        if (dist[me] > 40 && !seenBy(p)) {
            farAway(p, 18, 24);
            return;
        }

        if (modeTimer % 10 == 1) {
            if (dist[me] <= 1 || getDistanceSq(p) < 6 * 6) {
                getNavigator().tryMoveToEntityLiving(p, 1.0D);
            } else {
                int next = MazeRuntime.stepToward(layout, dist, me, 3);
                BlockPos wp = MazeRuntime.cellCenter(next);
                getNavigator().tryMoveToXYZ(wp.getX() + 0.5, wp.getY(), wp.getZ() + 0.5, 1.0D);
            }
        }

        // Unstick: if he has not moved for 3 seconds and nobody is looking, skip ahead along the route.
        if (++stuckTimer >= 60) {
            stuckTimer = 0;
            double moved = (posX - lastX) * (posX - lastX) + (posZ - lastZ) * (posZ - lastZ);
            lastX = posX;
            lastZ = posZ;
            if (moved < 0.25 && dist[me] > 1 && !seenBy(p)) {
                int next = MazeRuntime.stepToward(layout, dist, me, 2);
                if (next != me) teleportToCell(next);
            }
        }
    }

    private void walkAway(EntityPlayer p) {
        int pc = MazeLayout.cellAt(p.posX, p.posZ);
        if (pc < 0) return;
        int[] dist = MazeRuntime.distancesTo(layout(), pc);
        int c = MazeRuntime.cellAtDistance(layout(), dist, 6, 9, rand);
        if (c >= 0) {
            BlockPos wp = MazeRuntime.cellCenter(c);
            getNavigator().tryMoveToXYZ(wp.getX() + 0.5, wp.getY(), wp.getZ() + 0.5, 1.0D);
        }
    }

    /** Moves him to a spot that is `min`..`max` cells of walking away from the player. */
    public boolean farAway(EntityPlayer p, int min, int max) {
        int pc = MazeLayout.cellAt(p.posX, p.posZ);
        if (pc < 0) return false;
        int[] dist = MazeRuntime.distancesTo(layout(), pc);
        int c = MazeRuntime.cellAtDistance(layout(), dist, min, max, rand);
        if (c < 0) c = MazeRuntime.cellAtDistance(layout(), dist, 8, 200, rand);
        if (c < 0) return false;
        teleportToCell(c);
        return true;
    }

    private void teleportToCell(int cell) {
        BlockPos b = MazeRuntime.cellCenter(cell);
        setLocationAndAngles(b.getX() + 0.5, b.getY(), b.getZ() + 0.5, rand.nextFloat() * 360F, 0F);
        getNavigator().clearPath();
        lastX = posX;
        lastZ = posZ;
    }

    // ---------------------------------------------------------------------
    // straight at you, through anything

    /** The escape tracker hit 0: he appears close by and comes straight through the walls. */
    public void startRush(EntityPlayer p) {
        mode = RUSH;
        modeTimer = 0;
        boosting = true;
        noClip = true;
        setNoGravity(true);
        getNavigator().clearPath();
        double a = rand.nextDouble() * Math.PI * 2;
        setLocationAndAngles(p.posX + Math.cos(a) * 12, p.posY, p.posZ + Math.sin(a) * 12, 0F, 0F);
    }

    /** At the far end of the cobblestone hallway, by the door. */
    public void startHall(EntityPlayer p) {
        mode = HALL;
        modeTimer = 0;
        boosting = true;
        noClip = true;
        setNoGravity(true);
        getNavigator().clearPath();
        setLocationAndAngles(MazeStructures.HALL_DOOR_X + 1.5, MazeStructures.HALL_FLOOR + 1,
                MazeStructures.BRIDGE_Z + 0.5, -90F, 0F);
    }

    private void rush(EntityPlayer p, double stepLen, net.minecraft.util.SoundEvent step) {
        modeTimer++;
        motionX = motionY = motionZ = 0;
        double dx = p.posX - posX, dy = p.posY - posY, dz = p.posZ - posZ;
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        rotationYaw = (float) (MathHelper.atan2(dz, dx) * (180D / Math.PI)) - 90F;
        renderYawOffset = rotationYaw;
        rotationYawHead = rotationYaw;
        rotationPitch = 0;
        if (len > 0.001) {
            double k = Math.min(stepLen, len) / len;
            setPosition(posX + dx * k, posY + dy * k, posZ + dz * k);
            limbSwingAmount = 1.0F;
        }
        if (modeTimer % 4 == 0) playSound(step, 1.6F, 0.9F + rand.nextFloat() * 0.2F);
        if (len < 1.3 && p instanceof EntityPlayerMP) {
            QuietDamage.killInDimension(p);
            setDead();
        }
    }

    // ---------------------------------------------------------------------
    // the iron door scene

    /** Puts him on the bridge behind the player for the old scene at the iron door. */
    public void startScene(EntityPlayer p) {
        mode = SCENE;
        sceneTimer = 0;
        getNavigator().clearPath();
        double x = Math.min(p.posX + 22.0, MazeStructures.STAR_SPAWN.getX() + 0.5);
        setLocationAndAngles(x, MazeStructures.STAR_SPAWN.getY(), MazeStructures.BRIDGE_Z + 0.5, 90F, 0F);
    }

    private void scene(EntityPlayer p) {
        sceneTimer++;
        double dx = p.posX - posX, dz = p.posZ - posZ;
        rotationYaw = (float) (MathHelper.atan2(dz, dx) * (180D / Math.PI)) - 90F;
        rotationPitch = 0;
        if (sceneTimer == 30) {
            p.sendMessage(new TextComponentString("<*> why did you left me here"));
        } else if (sceneTimer == 90) {
            p.sendMessage(new TextComponentString("<*> booga"));
        } else if (sceneTimer > 105) {
            double len = Math.sqrt(dx * dx + dz * dz);
            if (len > 0.001) {
                double step = Math.min(0.36, len); // faster than a sprinting player
                setPosition(posX + dx / len * step, posY, posZ + dz / len * step);
                limbSwingAmount = 1.0F;
            }
            if (getDistance(p) < 1.3 && p instanceof EntityPlayerMP) {
                QuietDamage.killInDimension(p);
                setDead();
            }
        }
    }

    // ---------------------------------------------------------------------

    @Override
    public void writeEntityToNBT(NBTTagCompound nbt) {
        super.writeEntityToNBT(nbt);
        if (target != null) nbt.setUniqueId("StarTarget", target);
        nbt.setInteger("StarMode", mode);
        nbt.setInteger("StarLife", life);
        nbt.setInteger("StarScene", sceneTimer);
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound nbt) {
        super.readEntityFromNBT(nbt);
        target = nbt.hasUniqueId("StarTarget") ? nbt.getUniqueId("StarTarget") : null;
        mode = nbt.getInteger("StarMode");
        life = nbt.getInteger("StarLife");
        sceneTimer = nbt.getInteger("StarScene");
        if (mode == RUSH || mode == HALL) {
            noClip = true;
            setNoGravity(true);
            boosting = true;
        }
    }
}
