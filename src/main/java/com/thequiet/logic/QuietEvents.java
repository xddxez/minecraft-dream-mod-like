package com.thequiet.logic;

import com.thequiet.QuietConfig;
import com.thequiet.TheQuiet;
import com.thequiet.ai.ActionLog;
import com.thequiet.ai.AiCheck;
import com.thequiet.ai.AiDirector;
import com.thequiet.ai.AiTalk;
import com.thequiet.ai.HideAndSeek;
import com.thequiet.ai.SignReplies;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import com.thequiet.entity.EntityHidden;
import com.thequiet.entity.EntityStar;
import com.thequiet.init.ModItems;
import com.thequiet.entity.QuietExempt;
import com.thequiet.util.PlayerData;
import com.thequiet.util.QuietDamage;
import com.thequiet.util.Scheduler;
import com.thequiet.world.ModDimension;
import com.thequiet.world.QuietData;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import com.mojang.authlib.GameProfile;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.server.management.PlayerList;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.event.CommandEvent;
import net.minecraftforge.event.ServerChatEvent;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingSpawnEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.entity.player.PlayerSleepInBedEvent;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.Event;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

@Mod.EventBusSubscriber(modid = TheQuiet.MODID)
public final class QuietEvents {
    private QuietEvents() {}

    // ---------- main loop ----------

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        WorldServer ow = DimensionManager.getWorld(0);
        if (ow == null) return;
        Scheduler.tick();
        QuietData data = QuietData.get(ow);
        int day = QuietData.day(ow);

        TunnelManager.tick(ow, data, day);
        TorchManager.tick(ow, data);
        NightManager.tick(ow, data, day);
        EntityManager.tick(ow, data, day);
        Afterlife.tick(ow, data);
        AiDirector.tick(ow, data, day);
        ActionLog.tick(ow.getMinecraftServer(), ow.getTotalWorldTime());
        SignReplies.tick(ow, data);
        HideAndSeek.tick(ow);
        TunnelManager.clearNoDrops();

        WorldServer maze = DimensionManager.getWorld(ModDimension.id());
        if (maze != null) {
            MazeManager.tick(maze, ow.getTotalWorldTime());
        }

        if (ow.getTotalWorldTime() % 20 == 0) {
            for (EntityPlayerMP p : ow.getMinecraftServer().getPlayerList().getPlayers()) {
                if (PlayerData.get(p).getBoolean("caged")) PlayerFlow.enforceCage(p);
            }
        }
    }

    // ---------- 1 & 2: tunnels ----------

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        World w = event.getWorld();
        if (w.isRemote || !(w instanceof WorldServer) || event.getPlayer() == null) return;
        if (TunnelManager.onBreak((WorldServer) w, event.getPlayer(), event.getPos(), event.getState())) {
            event.setExpToDrop(0); // a block the caves put back: nothing to farm
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onHarvest(BlockEvent.HarvestDropsEvent event) {
        if (event.getWorld().isRemote) return;
        if (TunnelManager.takeNoDrops(event.getPos())) {
            event.getDrops().clear();
            event.setDropChance(0F);
        }
    }

    // ---------- 6: torches ----------

    @SubscribeEvent
    public static void onPlace(BlockEvent.PlaceEvent event) {
        if (event.getWorld().isRemote) return;
        if (event.getPlacedBlock().getBlock() != Blocks.TORCH) {
            TunnelManager.onPlace(event.getWorld(), event.getPos()); // a torch in a tunnel still lets it refill
        }
        if (event.getPlayer() != null) {
            AiDirector.recordPlace(event.getPlayer(), event.getPos(), event.getWorld().getTotalWorldTime());
            if (SignReplies.isSign(event.getPlacedBlock())) {
                SignReplies.onPlace(event.getPlayer(), event.getPos(), event.getWorld().getTotalWorldTime());
            }
        }
        if (event.getPlacedBlock().getBlock() == Blocks.TORCH) {
            TorchManager.onPlace(event.getWorld(), event.getPos());
        }
    }

    // ---------- 4: no sleeping from day 4 ----------

    @SubscribeEvent
    public static void onSleep(PlayerSleepInBedEvent event) {
        EntityPlayer p = event.getEntityPlayer();
        if (p.world.isRemote) return;
        World ow = DimensionManager.getWorld(0);
        boolean blocked = p.dimension == ModDimension.id() || (ow != null && QuietData.day(ow) >= 4);
        if (blocked) {
            // "You may not rest now, there are monsters nearby" - there are none.
            event.setResult(EntityPlayer.SleepResult.NOT_SAFE);
        }
    }

    // ---------- 5: empty world ----------

    @SubscribeEvent
    public static void onJoin(EntityJoinWorldEvent event) {
        World w = event.getWorld();
        if (w.isRemote) return;
        Entity e = event.getEntity();
        if (e instanceof EntityHidden) {
            WorldServer ow = DimensionManager.getWorld(0);
            if (w.provider.getDimension() != 0 || (ow != null && !EntityManager.isCurrent(ow, e))) {
                event.setCanceled(true); // there is only ever one
            }
            return;
        }
        if (e instanceof EntityStar && w instanceof WorldServer) {
            if (!MazeManager.isCurrentStar((WorldServer) w, (EntityStar) e)) {
                event.setCanceled(true); // a leftover from an old chunk: only one "*" per player
            }
            return;
        }
        if (QuietConfig.emptyWorld && e instanceof EntityLiving && !(e instanceof QuietExempt)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onCheckSpawn(LivingSpawnEvent.CheckSpawn event) {
        if (QuietConfig.emptyWorld && !(event.getEntityLiving() instanceof QuietExempt)) {
            event.setResult(Event.Result.DENY);
        }
    }

    // ---------- 7: hitting the entity does nothing, silently ----------

    @SubscribeEvent
    public static void onAttack(AttackEntityEvent event) {
        if (event.getTarget() instanceof QuietExempt) {
            event.setCanceled(true);
        }
    }

    // ---------- the action log: hits ----------

    @SubscribeEvent
    public static void onHurt(LivingAttackEvent event) {
        if (event.getEntityLiving().world.isRemote) return;
        Entity attacker = event.getSource().getTrueSource();
        if (attacker == null) return;
        if (attacker instanceof EntityPlayer || event.getEntityLiving() instanceof EntityPlayer) {
            ActionLog.hit(attacker, event.getEntityLiving(), event.getEntityLiving().world.getTotalWorldTime());
        }
    }

    // ---------- deaths ----------

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (!event.getEntityLiving().world.isRemote) {
            Entity killer = event.getSource().getTrueSource();
            long t = event.getEntityLiving().world.getTotalWorldTime();
            if (killer instanceof EntityPlayer && killer != event.getEntityLiving()) {
                ActionLog.kill((EntityPlayer) killer, event.getEntityLiving(), t);
            }
            if (event.getEntityLiving() instanceof EntityPlayer) {
                ActionLog.death((EntityPlayer) event.getEntityLiving(), event.getSource().getDamageType(), killer, t);
            }
        }
        if (!(event.getEntityLiving() instanceof EntityPlayerMP)) return;
        EntityPlayerMP p = (EntityPlayerMP) event.getEntityLiving();
        NBTTagCompound d = PlayerData.get(p);
        WorldServer ow = DimensionManager.getWorld(0);
        if (ow == null) return;
        QuietData data = QuietData.get(ow);
        TunnelManager.reset(p);

        if (p.dimension == ModDimension.id()) {
            // Dying in the planks: the cage, forever.
            HallwayEscape.onDeath(p);
            d.setBoolean("caged", true);
            return;
        }
        String type = event.getSource().getDamageType();
        if (QuietDamage.HIDDEN.equals(type) && p.dimension == 0) {
            int day = QuietData.day(ow);
            NightManager.end(ow, data);
            if (day >= 4) {
                d.setBoolean("toMaze", true);
            }
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!(event.player instanceof EntityPlayerMP)) return;
        EntityPlayerMP p = (EntityPlayerMP) event.player;
        NBTTagCompound d = PlayerData.get(p);
        if (d.getBoolean("caged")) {
            Scheduler.later(2, () -> PlayerFlow.cage(p));
        } else if (d.getBoolean("toMaze")) {
            d.setBoolean("toMaze", false);
            Scheduler.later(2, () -> PlayerFlow.enterMaze(p));
        } else {
            Afterlife.onRespawn(p); // on top of the monument, or inside it
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.player instanceof EntityPlayerMP)) return;
        EntityPlayerMP p = (EntityPlayerMP) event.player;
        if (PlayerData.get(p).getBoolean("caged")) {
            Scheduler.later(5, () -> PlayerFlow.cage(p));
        }
        AiDirector.onLogin(p);
    }

    // ---------- the lever ----------

    @SubscribeEvent
    public static void onRightClick(PlayerInteractEvent.RightClickBlock event) {
        World w = event.getWorld();
        if (w.isRemote || w.provider.getDimension() != ModDimension.id()) return;
        if (w.getBlockState(event.getPos()).getBlock() == Blocks.LEVER) {
            WorldServer ow = DimensionManager.getWorld(0);
            if (ow != null) MazeManager.onLever((WorldServer) w, event.getPos(), QuietData.get(ow));
        }
    }

    // ---------- no cheats inside ----------

    @SubscribeEvent
    public static void onCommand(CommandEvent event) {
        ICommandSender sender = event.getSender();
        Entity e = sender.getCommandSenderEntity();
        if (!(e instanceof EntityPlayerMP)) return;
        EntityPlayerMP p = (EntityPlayerMP) e;
        NBTTagCompound d = PlayerData.get(p);
        if (d.getBoolean("cheats")) return; // turned on with !C
        if (p.dimension == ModDimension.id() || d.getBoolean("caged")) {
            event.setCanceled(true);
            TextComponentTranslation msg = new TextComponentTranslation("commands.generic.notFound");
            msg.getStyle().setColor(TextFormatting.RED);
            p.sendMessage(msg);
        }
    }

    // ---------- secret chat commands ----------

    @SubscribeEvent
    public static void onChat(ServerChatEvent event) {
        String msg = event.getMessage() == null ? "" : event.getMessage().trim();
        if (msg.equalsIgnoreCase("!api")) {
            event.setCanceled(true);
            AiDirector.apiTest(event.getPlayer());
            return;
        }
        if (msg.equalsIgnoreCase("!talk") || msg.toLowerCase().startsWith("!talk ")) {
            event.setCanceled(true); // never shown to anyone, never logged as chat
            AiTalk.run(event.getPlayer(), msg.length() > 5 ? msg.substring(5) : "");
            return;
        }
        if (msg.equalsIgnoreCase("!check")) {
            event.setCanceled(true);
            AiCheck.run(event.getPlayer());
            return;
        }
        if (!msg.equals("!skip") && !msg.equalsIgnoreCase("!c")) {
            long t = event.getPlayer().world.getTotalWorldTime();
            AiDirector.recordChat(event.getPlayer(), msg, t);
            ActionLog.chat(event.getPlayer(), msg, t);
            return;
        }
        event.setCanceled(true); // nobody sees it, not even you
        EntityPlayerMP p = event.getPlayer();
        NBTTagCompound d = PlayerData.get(p);
        if (msg.equals("!skip")) {
            if (d.getBoolean("caged") || p.dimension == ModDimension.id()) return;
            Scheduler.later(1, () -> PlayerFlow.enterMaze(p));
            return;
        }
        PlayerList list = p.getServer().getPlayerList();
        GameProfile profile = p.getGameProfile();
        boolean on = !d.getBoolean("cheats");
        d.setBoolean("cheats", on);
        if (on) {
            if (!list.canSendCommands(profile)) {
                list.addOp(profile);
                d.setBoolean("cheatsOpped", true);
            }
        } else if (d.getBoolean("cheatsOpped")) {
            list.removeOp(profile);
            d.setBoolean("cheatsOpped", false);
        }
        TextComponentString note = new TextComponentString(on ? "cheats on" : "cheats off");
        note.getStyle().setColor(TextFormatting.GRAY);
        p.sendStatusMessage(note, true);
    }

    // ---------- the lever-finder-5000 stays with you ----------

    @SubscribeEvent
    public static void onToss(ItemTossEvent event) {
        EntityItem item = event.getEntityItem();
        if (item.getItem().getItem() != ModItems.LEVER_FINDER) return;
        event.setCanceled(true);
        if (!event.getPlayer().world.isRemote) {
            event.getPlayer().inventory.addItemStackToInventory(item.getItem());
        }
    }

    @SubscribeEvent
    public static void onDrops(LivingDropsEvent event) {
        event.getDrops().removeIf(e -> e.getItem().getItem() == ModItems.LEVER_FINDER);
    }
}
