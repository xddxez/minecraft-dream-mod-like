package com.thequiet.entity;

import net.minecraft.world.World;

/** The giant faceless Steve at the end of the hallway. The red light game moves it. */
public class EntityGiantSteve extends EntityQuietBase {

    public EntityGiantSteve(World world) {
        super(world);
        setSize(3.6F, 10.8F); // 6x a player, like the old Giant
        setSilent(true);
    }

    /** Sets which way the giant's whole body faces. */
    public void face(float yaw) {
        rotationYaw = yaw;
        rotationYawHead = yaw;
        renderYawOffset = yaw;
        prevRotationYaw = yaw;
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        rotationYawHead = rotationYaw;
        renderYawOffset = rotationYaw;
    }

    @Override
    protected void updateAITasks() {
        // controlled by RedLightGame
    }
}
