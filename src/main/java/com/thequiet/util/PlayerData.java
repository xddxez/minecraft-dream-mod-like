package com.thequiet.util;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;

/** Per-player flags that survive death (stored in Forge's persisted player NBT). */
public final class PlayerData {
    private PlayerData() {}

    public static NBTTagCompound get(EntityPlayer player) {
        NBTTagCompound entityData = player.getEntityData();
        if (!entityData.hasKey(EntityPlayer.PERSISTED_NBT_TAG, 10)) {
            entityData.setTag(EntityPlayer.PERSISTED_NBT_TAG, new NBTTagCompound());
        }
        NBTTagCompound persisted = entityData.getCompoundTag(EntityPlayer.PERSISTED_NBT_TAG);
        if (!persisted.hasKey("thequiet", 10)) {
            persisted.setTag("thequiet", new NBTTagCompound());
        }
        return persisted.getCompoundTag("thequiet");
    }
}
