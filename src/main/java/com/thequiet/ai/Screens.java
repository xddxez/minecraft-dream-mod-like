package com.thequiet.ai;

import com.thequiet.TheQuiet;
import com.thequiet.net.ShotRequestMessage;
import net.minecraft.entity.player.EntityPlayerMP;

import java.io.ByteArrayOutputStream;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * Now and then the server asks a player's game for one small picture of their screen, for the AI.
 * Only pictures it asked for are kept, only the newest one per player, and each is used once.
 */
public final class Screens {
    private static final int MAX_PARTS = 20;
    private static final int MAX_BYTES = 400 * 1024;
    private static final long KEEP_MS = 30000;
    private static final Random RNG = new Random();

    private static final class Pending {
        final int request;
        final long askedAt;
        byte[][] parts;
        int got;

        Pending(int request, long askedAt) {
            this.request = request;
            this.askedAt = askedAt;
        }
    }

    private static final Map<UUID, Pending> PENDING = new HashMap<>();
    private static final Map<UUID, byte[]> READY = new HashMap<>();
    private static final Map<UUID, Long> READY_AT = new HashMap<>();

    private Screens() {}

    public static void reset() {
        PENDING.clear();
        READY.clear();
        READY_AT.clear();
    }

    public static void request(EntityPlayerMP p) {
        int id = RNG.nextInt(Integer.MAX_VALUE);
        PENDING.put(p.getUniqueID(), new Pending(id, System.currentTimeMillis()));
        TheQuiet.NET.sendTo(new ShotRequestMessage(id), p);
    }

    /** True once the picture came in, or the player's game said no. */
    public static boolean answered(UUID id) {
        return READY.containsKey(id) || !PENDING.containsKey(id);
    }

    /** The newest picture as a data: URL, used once; null if there is none. */
    public static String take(UUID id) {
        byte[] jpg = READY.remove(id);
        Long at = READY_AT.remove(id);
        PENDING.remove(id);
        if (jpg == null || at == null || System.currentTimeMillis() - at > KEEP_MS) return null;
        return "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(jpg);
    }

    public static void receive(EntityPlayerMP p, int request, int index, int total, byte[] data) {
        UUID id = p.getUniqueID();
        Pending pen = PENDING.get(id);
        if (pen == null || pen.request != request) return; // not asked for: ignored
        if (System.currentTimeMillis() - pen.askedAt > 20000) {
            PENDING.remove(id);
            return;
        }
        if (total == 0) { // their game has screen pictures turned off
            PENDING.remove(id);
            return;
        }
        if (total < 1 || total > MAX_PARTS || index < 0 || index >= total) {
            PENDING.remove(id);
            return;
        }
        if (pen.parts == null) pen.parts = new byte[total][];
        if (pen.parts.length != total || pen.parts[index] != null) {
            PENDING.remove(id);
            return;
        }
        pen.parts[index] = data;
        pen.got++;
        if (pen.got < total) return;
        ByteArrayOutputStream all = new ByteArrayOutputStream();
        for (byte[] b : pen.parts) {
            all.write(b, 0, b.length);
            if (all.size() > MAX_BYTES) {
                PENDING.remove(id);
                return;
            }
        }
        byte[] jpg = all.toByteArray();
        PENDING.remove(id);
        if (jpg.length < 4 || (jpg[0] & 0xFF) != 0xFF || (jpg[1] & 0xFF) != 0xD8) return; // not a JPEG
        READY.put(id, jpg);
        READY_AT.put(id, System.currentTimeMillis());
    }
}
