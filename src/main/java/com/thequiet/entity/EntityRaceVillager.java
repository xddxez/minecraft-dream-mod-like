package com.thequiet.entity;

import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.DataSerializers;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.util.EnumHand;
import net.minecraft.world.World;

/** One of the 100 villagers racing down the hallway. Turns black when caught. */
public class EntityRaceVillager extends EntityQuietBase {
    private static final DataParameter<Boolean> ELIMINATED =
            EntityDataManager.createKey(EntityRaceVillager.class, DataSerializers.BOOLEAN);

    public enum Mode { STOP, FORWARD, FLEE }

    private Mode mode = Mode.STOP;
    private final double speedMult;
    private int pause;
    /** Ticks after the giant starts turning before this villager reacts. */
    public int reactDelay;
    /** Ticks after green light before this villager starts moving again. */
    public int startDelay;

    public EntityRaceVillager(World world) {
        super(world);
        setSize(0.6F, 1.95F);
        speedMult = 0.75 + rand.nextDouble() * 0.3;
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        dataManager.register(ELIMINATED, false);
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(0.5D);
    }

    public boolean isEliminated() {
        return dataManager.get(ELIMINATED);
    }

    public void eliminate() {
        dataManager.set(ELIMINATED, true);
        mode = Mode.STOP;
    }

    public void setMode(Mode mode) {
        if (!isEliminated()) this.mode = mode;
    }

    public Mode getMode() {
        return mode;
    }

    /** Some villagers hesitate on their own during green light. */
    public void hesitate(int ticks) {
        pause = ticks;
    }

    public boolean isMoving() {
        return !isEliminated() && mode != Mode.STOP && pause <= 0;
    }

    private void halt() {
        getMoveHelper().setMoveTo(posX, posY, posZ, 0.0D);
        getNavigator().clearPath();
        motionX = 0;
        motionZ = 0;
        moveForward = 0;
        moveStrafing = 0;
    }

    @Override
    protected void updateAITasks() {
        if (isEliminated()) {
            halt();
            return;
        }
        if (pause > 0) {
            pause--;
            halt();
            return;
        }
        switch (mode) {
            case FORWARD:
                getMoveHelper().setMoveTo(posX + 4, posY, posZ, speedMult);
                break;
            case FLEE:
                getMoveHelper().setMoveTo(posX - 4, posY, posZ, 1.3D);
                break;
            default:
                halt();
        }
    }

    @Override
    public boolean processInteract(EntityPlayer player, EnumHand hand) {
        return false;
    }
}
