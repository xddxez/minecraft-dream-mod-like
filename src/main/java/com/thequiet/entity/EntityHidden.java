package com.thequiet.entity;

import com.thequiet.init.ModSounds;
import com.thequiet.util.QuietDamage;
import com.thequiet.util.Spots;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.passive.EntityAmbientCreature;
import net.minecraft.entity.passive.EntityAnimal;
import net.minecraft.entity.passive.EntityWaterMob;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ITeleporter;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * The entity. No name, no model, no sound, cannot be killed.
 * Only its hitbox (F3+B) and its subtitles give it away.
 */
public class EntityHidden extends EntityCreature implements QuietExempt {
    public enum State { IDLE, HUNTING, FLYING, DORMANT }

    private State state = State.IDLE;
    private UUID targetId;
    private UUID dormantFor;
    private int soundTimer;
    private int attackCooldown;
    private int repathTimer;
    private int animalTimer;

    public EntityHidden(World world) {
        super(world);
        setSize(0.6F, 2.9F); // enderman hitbox
        setSilent(true);
        enablePersistence();
        isImmuneToFire = true;
        experienceValue = 0;
    }

    @Override
    protected void initEntityAI() {
        // all behaviour is in updateAITasks
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(20.0D);
        getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(0.3D);
        getEntityAttribute(SharedMonsterAttributes.FOLLOW_RANGE).setBaseValue(128.0D);
        getAttributeMap().registerAttribute(SharedMonsterAttributes.ATTACK_DAMAGE).setBaseValue(20.0D);
    }

    public State getState() {
        return state;
    }

    // ---------- cannot be hurt, killed, pushed or heard ----------

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isEntityInvulnerable(DamageSource source) {
        return true;
    }

    @Override
    public void onKillCommand() {
        // /kill and /kill @e do nothing
    }

    @Override
    protected void outOfWorld() {
        setPosition(posX, 80, posZ);
    }

    @Nullable
    @Override
    public Entity changeDimension(int dimensionIn, ITeleporter teleporter) {
        return null; // never leaves through portals
    }

    @Override
    public boolean canBePushed() {
        return false;
    }

    @Override
    protected void collideWithEntity(Entity entityIn) {
    }

    @Override
    public boolean canBeCollidedWith() {
        return state != State.DORMANT;
    }

    @Override
    protected boolean canDespawn() {
        return false;
    }

    @Override
    public boolean isPushedByWater() {
        return false;
    }

    @Nullable
    @Override
    protected SoundEvent getAmbientSound() {
        return null;
    }

    @Nullable
    @Override
    protected SoundEvent getHurtSound(DamageSource src) {
        return null;
    }

    @Nullable
    @Override
    protected SoundEvent getDeathSound() {
        return null;
    }

    @Override
    protected void playStepSound(BlockPos pos, Block blockIn) {
    }

    @Override
    public void fall(float distance, float damageMultiplier) {
    }

    // ---------- behaviour ----------

    private void play(SoundEvent sound) {
        world.playSound(null, posX, posY + 1.5, posZ, sound, SoundCategory.HOSTILE, 4.0F, 1.0F);
    }

    @Nullable
    private EntityPlayer nearestPlayer() {
        EntityPlayer best = null;
        double bestD = Double.MAX_VALUE;
        for (EntityPlayer p : world.playerEntities) {
            if (p.isSpectator() || p.isDead || com.thequiet.logic.Afterlife.isIn(p)) continue;
            double d = getDistanceSq(p);
            if (d < bestD) {
                bestD = d;
                best = p;
            }
        }
        return best;
    }

    public void relocateNear(EntityPlayer p) {
        BlockPos spot = Spots.near(world, p, 30.0, rand);
        setLocationAndAngles(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, rand.nextFloat() * 360F, 0);
        getNavigator().clearPath();
        motionX = motionY = motionZ = 0;
    }

    private void becomeIdle() {
        state = State.IDLE;
        targetId = null;
        noClip = false;
        setNoGravity(false);
        getNavigator().clearPath();
    }

    @Override
    protected void updateAITasks() {
        if (world.provider.getDimension() != 0) return;
        if (attackCooldown > 0) attackCooldown--;

        switch (state) {
            case IDLE: tickIdle(); break;
            case HUNTING: tickHunting(); break;
            case FLYING: tickFlying(); break;
            case DORMANT: tickDormant(); break;
        }

        // Animals that come within 5 blocks randomly vanish.
        if (state != State.DORMANT && ++animalTimer >= 20) {
            animalTimer = 0;
            AxisAlignedBB box = getEntityBoundingBox().grow(5.0);
            for (EntityLiving l : world.getEntitiesWithinAABB(EntityLiving.class, box)) {
                if (l instanceof QuietExempt) continue;
                boolean animal = l instanceof EntityAnimal || l instanceof EntityAmbientCreature || l instanceof EntityWaterMob;
                if (animal && rand.nextInt(4) == 0) {
                    l.setDead();
                }
            }
        }
    }

    private void tickIdle() {
        EntityPlayer p = nearestPlayer();
        getNavigator().clearPath();
        if (p == null) return;
        getLookHelper().setLookPositionWithEntity(p, 30F, 30F);
        double dist = getDistance(p);

        if (p.isCreative()) {
            if (dist <= 15.0) {
                state = State.FLYING;
                targetId = p.getUniqueID();
                return;
            }
        } else if (dist <= 7.0) {
            state = State.HUNTING;
            targetId = p.getUniqueID();
            soundTimer = 0;
            play(ModSounds.SCREAMING);
            return;
        } else if (dist > 48.0 && ticksExisted % 100 == 0) {
            relocateNear(p); // keeps watching from about 30 blocks away
        }

        if (++soundTimer >= 40) {
            soundTimer = 0;
            play(ModSounds.WATCHING);
        }
    }

    private void tickHunting() {
        EntityPlayer t = targetId == null ? null : world.getPlayerEntityByUUID(targetId);
        if (t == null || t.isDead || t.isSpectator() || t.world != world) {
            becomeIdle();
            return;
        }
        if (t.isCreative()) {
            if (getDistance(t) <= 15.0) {
                state = State.FLYING;
            } else {
                becomeIdle();
            }
            return;
        }
        if (--repathTimer <= 0) {
            repathTimer = 10;
            if (!getNavigator().tryMoveToEntityLiving(t, 1.5D)) {
                getMoveHelper().setMoveTo(t.posX, t.posY, t.posZ, 1.5D);
            }
        }
        getLookHelper().setLookPositionWithEntity(t, 30F, 30F);
        if (getDistanceSq(t) < 4.0D && attackCooldown <= 0) {
            attackCooldown = 20;
            swingArm(EnumHand.MAIN_HAND);
            QuietDamage.hit(this, t, 20.0F, false);
        }
        if (++soundTimer >= 40) {
            soundTimer = 0;
            play(ModSounds.SCREAMING);
        }
    }

    private void tickFlying() {
        EntityPlayer t = targetId == null ? null : world.getPlayerEntityByUUID(targetId);
        if (t == null || t.isDead || !t.isCreative() || t.world != world) {
            becomeIdle();
            return;
        }
        noClip = true;
        setNoGravity(true);
        getNavigator().clearPath();
        double dx = t.posX - posX, dy = t.posY - posY, dz = t.posZ - posZ;
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len > 0.001) {
            double step = Math.min(0.9, len);
            setPosition(posX + dx / len * step, posY + dy / len * step, posZ + dz / len * step);
            rotationYaw = (float) (MathHelper.atan2(dz, dx) * (180D / Math.PI)) - 90F;
        }
        motionX = motionY = motionZ = 0;

        // Breaks through anything in its way, with the normal break sounds.
        AxisAlignedBB bb = getEntityBoundingBox();
        BlockPos min = new BlockPos(bb.minX, bb.minY, bb.minZ);
        BlockPos max = new BlockPos(bb.maxX, bb.maxY, bb.maxZ);
        for (BlockPos.MutableBlockPos bp : BlockPos.getAllInBoxMutable(min, max)) {
            IBlockState s = world.getBlockState(bp);
            if (!s.getBlock().isAir(s, world, bp) && s.getBlockHardness(world, bp) >= 0) {
                world.destroyBlock(bp.toImmutable(), false);
            }
        }

        if (getEntityBoundingBox().grow(0.25).intersects(t.getEntityBoundingBox())) {
            QuietDamage.hit(this, t, 1.0E6F, true);
            state = State.DORMANT;
            dormantFor = t.getUniqueID();
            targetId = null;
            setPosition(posX, 300, posZ); // gone until they play survival again
        }
    }

    private void tickDormant() {
        noClip = true;
        setNoGravity(true);
        motionX = motionY = motionZ = 0;
        EntityPlayer p = dormantFor == null ? null : world.getPlayerEntityByUUID(dormantFor);
        if (p == null) {
            p = nearestPlayer();
            if (p == null || p.isCreative()) return;
        }
        if (!p.isDead && !p.isCreative() && !p.isSpectator() && p.world == world) {
            becomeIdle();
            dormantFor = null;
            relocateNear(p);
        }
    }

    // ---------- saving ----------

    @Override
    public void writeEntityToNBT(NBTTagCompound nbt) {
        super.writeEntityToNBT(nbt);
        nbt.setInteger("QuietState", state.ordinal());
        if (targetId != null) nbt.setUniqueId("QuietTarget", targetId);
        if (dormantFor != null) nbt.setUniqueId("QuietDormant", dormantFor);
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound nbt) {
        super.readEntityFromNBT(nbt);
        int s = nbt.getInteger("QuietState");
        state = State.values()[MathHelper.clamp(s, 0, State.values().length - 1)];
        targetId = nbt.hasUniqueId("QuietTarget") ? nbt.getUniqueId("QuietTarget") : null;
        dormantFor = nbt.hasUniqueId("QuietDormant") ? nbt.getUniqueId("QuietDormant") : null;
        if (state == State.FLYING) becomeIdle();
    }
}
