package com.thequiet.entity;

import com.thequiet.ai.HideAndSeek;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

/**
 * The hide and seek being: no name, flies through stone, cannot be hurt or killed.
 * HideAndSeek steers it; it only moves where it is told, at the speed it is told.
 */
public class EntitySeeker extends EntityQuietBase {
    private double goalX, goalY, goalZ, speed;
    private boolean hasGoal;

    public EntitySeeker(World world) {
        super(world);
        setSize(0.5F, 2.6F);
        noClip = true;
        setNoGravity(true);
    }

    /** Where to fly to and how fast (blocks per tick). */
    public void steer(double x, double y, double z, double blocksPerTick) {
        goalX = x;
        goalY = y;
        goalZ = z;
        speed = blocksPerTick;
        hasGoal = true;
    }

    @Override
    public void onLivingUpdate() {
        noClip = true;
        if (world.isRemote) {
            super.onLivingUpdate(); // smooth movement on the client
            return;
        }
        if (!HideAndSeek.isCurrent(this)) {
            setDead(); // left over from a game that already ended (or the server restarted)
            return;
        }
        if (!hasGoal) return;
        double dx = goalX - posX, dy = goalY - posY, dz = goalZ - posZ;
        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (dist < 1.0E-3) {
            motionX = motionY = motionZ = 0;
            return;
        }
        double step = Math.min(speed, dist);
        motionX = dx / dist * step;
        motionY = dy / dist * step;
        motionZ = dz / dist * step;
        setPosition(posX + motionX, posY + motionY, posZ + motionZ);
        float yaw = (float) (MathHelper.atan2(dz, dx) * (180D / Math.PI)) - 90.0F;
        rotationYaw = yaw;
        rotationYawHead = yaw;
        renderYawOffset = yaw;
        rotationPitch = (float) -(MathHelper.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * (180D / Math.PI));
        velocityChanged = true;
    }

    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    @Override
    public boolean isPushedByWater() {
        return false;
    }

    @Override
    protected boolean canTriggerWalking() {
        return false;
    }

    @Override
    public boolean isInRangeToRenderDist(double distance) {
        return distance < 160 * 160;
    }

    @Override
    public boolean isEntityInsideOpaqueBlock() {
        return false; // never suffocates
    }

    @Override
    public void applyEntityCollision(Entity entityIn) {
    }
}
