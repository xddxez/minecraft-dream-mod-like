package com.thequiet.entity;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityCreature;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ITeleporter;

import javax.annotation.Nullable;

/** Shared base for the plank dimension's creatures: cannot be hurt, killed or moved by players. */
public abstract class EntityQuietBase extends EntityCreature implements QuietExempt {

    public EntityQuietBase(World world) {
        super(world);
        enablePersistence();
        isImmuneToFire = true;
        experienceValue = 0;
    }

    @Override
    protected void initEntityAI() {
    }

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
    }

    @Override
    protected boolean canDespawn() {
        return false;
    }

    @Override
    public boolean canBePushed() {
        return false;
    }

    @Override
    protected void collideWithNearbyEntities() {
    }

    @Override
    public void fall(float distance, float damageMultiplier) {
    }

    @Nullable
    @Override
    public Entity changeDimension(int dimensionIn, ITeleporter teleporter) {
        return null;
    }

    /** Removes the creature for real (normal setDead is fine, this just reads better). */
    public void remove() {
        setDead();
    }
}
