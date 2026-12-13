package com.thequiet.ai;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.common.DimensionManager;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * While a DeepSeek key is set, the server writes down, with a time, every hotbar switch, chat message,
 * death, hit and kill. Everything goes to thequiet-actions.log in the world folder; the latest few
 * for each player go into their AI report.
 */
public final class ActionLog {
    private static final int KEEP = 15;
    private static final long MAX_FILE = 10L * 1024 * 1024;

    private static final Map<UUID, Deque<Entry>> RECENT = new HashMap<>();
    private static final Map<UUID, Integer> SLOT = new HashMap<>();
    private static final Map<String, Long> LAST_HIT = new HashMap<>();
    private static final ExecutorService WRITER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "TheQuiet-ActionLog");
        t.setDaemon(true);
        return t;
    });
    private static BufferedWriter out;
    private static File file;

    private ActionLog() {}

    public static final class Entry {
        public final long tick;
        public final String kind;
        public final String text;

        Entry(long tick, String kind, String text) {
            this.tick = tick;
            this.kind = kind;
            this.text = text;
        }
    }

    public static void reset() {
        RECENT.clear();
        SLOT.clear();
        LAST_HIT.clear();
        WRITER.submit(ActionLog::close);
    }

    /** Called every server tick: notices hotbar switches. */
    public static void tick(MinecraftServer server, long now) {
        if (!DeepSeek.hasKey()) return;
        for (EntityPlayerMP p : server.getPlayerList().getPlayers()) {
            int slot = p.inventory.currentItem;
            Integer old = SLOT.put(p.getUniqueID(), slot);
            if (old == null || old == slot) continue;
            ItemStack held = p.inventory.getStackInSlot(slot);
            String what = held.isEmpty() ? "nothing" : String.valueOf(held.getItem().getRegistryName());
            // scrolling through the bar quickly counts as one switch
            Deque<Entry> d = RECENT.get(p.getUniqueID());
            if (d != null && !d.isEmpty() && d.peekLast().kind.equals("hotbar") && now - d.peekLast().tick < 20) {
                d.removeLast();
            }
            add(p, now, "hotbar", "switched to hotbar slot " + (slot + 1) + " (" + what + ")");
        }
    }

    public static void chat(EntityPlayer p, String msg, long now) {
        if (!DeepSeek.hasKey()) return;
        add(p, now, "chat", "said in chat: " + msg);
    }

    public static void death(EntityPlayer p, String cause, Entity killer, long now) {
        if (!DeepSeek.hasKey()) return;
        add(p, now, "death", "died (" + cause + (killer != null ? ", by " + killer.getName() : "") + ")");
    }

    public static void kill(EntityPlayer killer, Entity victim, long now) {
        if (!DeepSeek.hasKey()) return;
        add(killer, now, "kill", "killed " + victim.getName());
    }

    /** A hit: written once per attacker and target every half second, so a fight isn't hundreds of lines. */
    public static void hit(Entity attacker, Entity target, long now) {
        if (!DeepSeek.hasKey() || attacker == target) return;
        String k = attacker.getUniqueID() + ">" + target.getUniqueID();
        Long last = LAST_HIT.get(k);
        if (last != null && now - last < 10) return;
        LAST_HIT.put(k, now);
        if (LAST_HIT.size() > 2000) LAST_HIT.clear();
        if (attacker instanceof EntityPlayer) add((EntityPlayer) attacker, now, "hit", "hit " + target.getName());
        if (target instanceof EntityPlayer) add((EntityPlayer) target, now, "hit", "was hit by " + attacker.getName());
    }

    /** The newest entries for one player, oldest first. */
    public static List<Entry> recent(UUID id) {
        Deque<Entry> d = RECENT.get(id);
        return d == null ? new ArrayList<>() : new ArrayList<>(d);
    }

    private static void add(EntityPlayer p, long now, String kind, String text) {
        Deque<Entry> d = RECENT.computeIfAbsent(p.getUniqueID(), k -> new ArrayDeque<>());
        d.addLast(new Entry(now, kind, text));
        while (d.size() > KEEP) d.removeFirst();
        String line = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date()) + " tick " + now + " "
                + p.getName() + " (dim " + p.dimension + " at " + (int) Math.floor(p.posX) + " "
                + (int) Math.floor(p.posY) + " " + (int) Math.floor(p.posZ) + ") " + kind + ": "
                + text.replace('\n', ' ').replace('\r', ' ');
        WRITER.submit(() -> write(line));
    }

    private static void write(String line) {
        try {
            if (out == null) {
                File root = DimensionManager.getCurrentSaveRootDirectory();
                if (root == null) return;
                file = new File(root, "thequiet-actions.log");
                if (file.length() > MAX_FILE) {
                    File old = new File(root, "thequiet-actions.old.log");
                    old.delete();
                    file.renameTo(old);
                }
                out = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(file, true), StandardCharsets.UTF_8));
            }
            out.write(line);
            out.newLine();
            out.flush();
            if (file.length() > MAX_FILE) close();
        } catch (Exception e) {
            AiActions.LOG.warn("Could not write the action log ({})", e.getClass().getSimpleName());
            close();
        }
    }

    private static void close() {
        try {
            if (out != null) out.close();
        } catch (Exception ignored) {
        }
        out = null;
    }
}
