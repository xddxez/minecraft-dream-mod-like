package com.thequiet.logic;

import com.thequiet.init.ModItems;
import com.thequiet.util.PlayerData;
import com.thequiet.util.Teleport;
import com.thequiet.world.ModDimension;
import com.thequiet.world.MazeStructures;
import com.thequiet.world.QuietData;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.MobEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;

/** Moving players into the plank dimension and into the bedrock cage. */
public final class PlayerFlow {
    private PlayerFlow() {}

    public static WorldServer maze(EntityPlayerMP anyPlayer) {
        WorldServer w = anyPlayer.getServer().getWorld(ModDimension.id());
        QuietData data = QuietData.get(DimensionManager.getWorld(0));
        if (!data.mazeBuilt) {
            MazeStructures.buildMaze(w);
            data.mazeBuilt = true;
            data.markDirty();
        }
        return w;
    }

    /** Killed by the entity on day 4: wake up in the planks with nothing. */
    public static void enterMaze(EntityPlayerMP p) {
        WorldServer w = maze(p);
        // A fresh run: if nobody else is in the maze, the lever goes back up and the iron door shuts.
        QuietData data = QuietData.get(DimensionManager.getWorld(0));
        if (data.leverPulled) {
            boolean others = false;
            for (EntityPlayerMP o : MazeRuntime.mazePlayers(w)) {
                if (o != p && PlayerData.get(o).getBoolean("inMaze")) others = true;
            }
            if (!others) {
                MazeStructures.resetLever(w);
                data.leverPulled = false;
                data.markDirty();
            }
        }
        p.inventory.clear();
        p.inventory.addItemStackToInventory(new ItemStack(ModItems.LEVER_FINDER));
        p.setGameType(GameType.ADVENTURE);
        BlockPos s = MazeStructures.SPAWN;
        Teleport.to(p, ModDimension.id(), s.getX() + 0.5, s.getY(), s.getZ() + 0.5, p.world.rand.nextFloat() * 360F);
        NBTTagCompound d = PlayerData.get(p);
        Afterlife.clear(d);
        d.setBoolean("inMaze", true);
        d.setLong("mazeStart", p.getServer().getWorld(0).getTotalWorldTime());
        d.setBoolean("starJoined", false);
        d.setBoolean("sceneDone", false);
        d.removeTag("starIdMost");
        d.removeTag("starIdLeast");
        d.removeTag("escapeStart");
        d.setBoolean("escaped", false);
        d.setBoolean("rushing", false);
        d.setBoolean("inHall", false);
        d.setBoolean("hallStar", false);
        d.setInteger("mazeFood", Math.max(p.getFoodStats().getFoodLevel(), 6));
    }

    public static void cage(EntityPlayerMP p) {
        WorldServer w = maze(p);
        NBTTagCompound d = PlayerData.get(p);
        QuietData data = QuietData.get(DimensionManager.getWorld(0));
        if (!d.hasKey("cageIndex")) {
            d.setInteger("cageIndex", data.nextCage++);
            data.markDirty();
        }
        int idx = d.getInteger("cageIndex");
        BlockPos c = MazeStructures.cagePos(idx);
        if (w.getBlockState(c.down()).getBlock() != net.minecraft.init.Blocks.BEDROCK) {
            MazeStructures.buildCage(w, idx);
        }
        d.setBoolean("caged", true);
        d.setBoolean("inHall", false);
        d.setBoolean("inMaze", false);
        p.inventory.clear();
        p.setGameType(GameType.ADVENTURE);
        Teleport.to(p, ModDimension.id(), c.getX() + 0.5, c.getY(), c.getZ() + 0.5, p.rotationYaw);
    }

    /** Keeps caged players in their cage, forever. */
    public static void enforceCage(EntityPlayerMP p) {
        NBTTagCompound d = PlayerData.get(p);
        BlockPos c = MazeStructures.cagePos(d.getInteger("cageIndex"));
        if (p.isDead) return;
        if (!d.getBoolean("cheats") && p.interactionManager.getGameType() != GameType.ADVENTURE) {
            p.setGameType(GameType.ADVENTURE);
        }
        if (p.dimension != ModDimension.id()
                || p.getDistanceSq(c.getX() + 0.5, c.getY(), c.getZ() + 0.5) > 1.5) {
            cage(p);
        }
        p.addPotionEffect(new PotionEffect(MobEffects.SATURATION, 40, 0, false, false));
    }
}
