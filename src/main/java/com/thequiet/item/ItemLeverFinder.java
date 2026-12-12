package com.thequiet.item;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/** lever-finder-5000: hold it and it tells you how close the lever is. It will not leave your hands. */
public class ItemLeverFinder extends Item {
    public ItemLeverFinder() {
        setMaxStackSize(1);
        setRegistryName("thequiet", "lever_finder_5000");
    }

    /** Always shows this exact name, in every language. */
    @Override
    public String getItemStackDisplayName(ItemStack stack) {
        return "lever-finder-5000";
    }

    @Override
    public boolean onDroppedByPlayer(ItemStack item, EntityPlayer player) {
        return false;
    }
}
