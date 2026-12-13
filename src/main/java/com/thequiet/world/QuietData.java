package com.thequiet.world;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.World;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Everything the mod remembers about a world, saved with the world. */
public class QuietData extends WorldSavedData {
    public static final String NAME = "thequiet";

    public static class TunnelRec {
        public final int stateId;
        public final UUID owner;

        public TunnelRec(int stateId, UUID owner) {
            this.stateId = stateId;
            this.owner = owner;
        }
    }

    public static class TorchRec {
        public final int dim;
        public final long pos;
        public final long placedAt;

        public TorchRec(int dim, long pos, long placedAt) {
            this.dim = dim;
            this.pos = pos;
            this.placedAt = placedAt;
        }
    }

    /** A sign a player wrote on, and the reply waiting for it. */
    public static class SignRec {
        public long pos;
        public UUID author;
        public String authorName = "";
        public String text = "";
        public long writtenAt;
        /** The reply to write once nobody is looking; null until DeepSeek answers. */
        public String reply;
        public boolean asked;
        public boolean replied;
        public int tries;
        /** 0 a normal answer, 1 the reply asks "want to play a game?", 2 the reply is "here i come" and starts the game. */
        public int game;

        NBTTagCompound save() {
            NBTTagCompound c = new NBTTagCompound();
            c.setLong("p", pos);
            if (author != null) c.setUniqueId("a", author);
            c.setString("n", authorName);
            c.setString("t", text);
            c.setLong("w", writtenAt);
            if (reply != null) c.setString("r", reply);
            c.setBoolean("done", replied);
            c.setInteger("tries", tries);
            if (game != 0) c.setInteger("g", game);
            return c;
        }

        static SignRec load(NBTTagCompound c) {
            SignRec r = new SignRec();
            r.pos = c.getLong("p");
            r.author = c.hasUniqueId("a") ? c.getUniqueId("a") : null;
            r.authorName = c.getString("n");
            r.text = c.getString("t");
            r.writtenAt = c.getLong("w");
            r.reply = c.hasKey("r") ? c.getString("r") : null;
            r.replied = c.getBoolean("done");
            r.tries = c.getInteger("tries");
            r.game = c.getInteger("g");
            r.asked = r.reply != null || r.replied; // an unanswered question is asked again after a restart
            return r;
        }
    }

    /** Overworld signs players wrote on, oldest first (at most 300). */
    public final List<SignRec> signs = new ArrayList<>();

    /** Most tunnel holes and refilled blocks remembered; the oldest are forgotten first. */
    public static final int MAX_TUNNELS = 20000;

    /** Overworld tunnel holes, keyed by BlockPos.toLong(), oldest first. */
    public final Map<Long, TunnelRec> tunnels = new LinkedHashMap<Long, TunnelRec>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, TunnelRec> eldest) {
            return size() > MAX_TUNNELS;
        }
    };
    /** Blocks the caves put back (or the AI placed). Breaking one gives nothing, so they can't be farmed. */
    public final Set<Long> refilled = new LinkedHashSet<>();

    public void addRefilled(long pos) {
        refilled.add(pos);
        if (refilled.size() > MAX_TUNNELS) {
            java.util.Iterator<Long> it = refilled.iterator();
            it.next();
            it.remove();
        }
    }
    public final List<TorchRec> torches = new ArrayList<>();

    public boolean entitySpawned;
    public UUID entityId;

    public boolean nightActive;
    public boolean nightDone;
    public long nightTime;

    public boolean mazeBuilt;
    public boolean hallwayBuilt;
    public boolean leverPulled;
    public int nextCage;

    /** Maze passages the shifting walls have closed (edge ids from MazeLayout). */
    public final Set<Integer> closedEdges = new HashSet<>();
    /** Maze rooms whose lights went out for good after a blackout. */
    public final Set<Integer> lostRooms = new HashSet<>();

    /** After the plank rooms: the farthest anyone has walked from world spawn, in blocks. */
    public int afterMax;
    /** Every tree is gone, everywhere. */
    public boolean treesGone;
    /** The bedrock monument at spawn: where it stands and how far it is built. */
    public boolean monumentPlaced;
    public boolean monumentBuilt;
    public int monumentX, monumentY, monumentZ;
    public int monumentProgress;

    public QuietData() {
        super(NAME);
    }

    public QuietData(String name) {
        super(name);
    }

    public static QuietData get(World overworld) {
        MapStorage storage = overworld.getMapStorage();
        QuietData data = (QuietData) storage.getOrLoadData(QuietData.class, NAME);
        if (data == null) {
            data = new QuietData();
            storage.setData(NAME, data);
        }
        return data;
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        tunnels.clear();
        NBTTagList t = nbt.getTagList("tunnels", 10);
        for (int i = 0; i < t.tagCount(); i++) {
            NBTTagCompound c = t.getCompoundTagAt(i);
            tunnels.put(c.getLong("p"), new TunnelRec(c.getInteger("s"), c.getUniqueId("o")));
        }
        refilled.clear();
        int[] rf = nbt.getIntArray("refilled");
        for (int i = 0; i + 1 < rf.length; i += 2) {
            refilled.add(((long) rf[i] << 32) | (rf[i + 1] & 0xFFFFFFFFL));
        }
        signs.clear();
        NBTTagList sg = nbt.getTagList("signs", 10);
        for (int i = 0; i < sg.tagCount(); i++) signs.add(SignRec.load(sg.getCompoundTagAt(i)));
        torches.clear();
        NBTTagList l = nbt.getTagList("torches", 10);
        for (int i = 0; i < l.tagCount(); i++) {
            NBTTagCompound c = l.getCompoundTagAt(i);
            torches.add(new TorchRec(c.getInteger("d"), c.getLong("p"), c.getLong("t")));
        }
        entitySpawned = nbt.getBoolean("entitySpawned");
        entityId = nbt.hasUniqueId("entityId") ? nbt.getUniqueId("entityId") : null;
        nightActive = nbt.getBoolean("nightActive");
        nightDone = nbt.getBoolean("nightDone");
        nightTime = nbt.getLong("nightTime");
        mazeBuilt = nbt.getBoolean("mazeBuilt");
        hallwayBuilt = nbt.getBoolean("hallwayBuilt");
        leverPulled = nbt.getBoolean("leverPulled");
        nextCage = nbt.getInteger("nextCage");
        closedEdges.clear();
        for (int e : nbt.getIntArray("closedEdges")) closedEdges.add(e);
        lostRooms.clear();
        for (int r : nbt.getIntArray("lostRooms")) lostRooms.add(r);
        afterMax = nbt.getInteger("afterMax");
        treesGone = nbt.getBoolean("treesGone");
        monumentPlaced = nbt.getBoolean("monumentPlaced");
        monumentBuilt = nbt.getBoolean("monumentBuilt");
        monumentX = nbt.getInteger("monumentX");
        monumentY = nbt.getInteger("monumentY");
        monumentZ = nbt.getInteger("monumentZ");
        monumentProgress = nbt.getInteger("monumentProgress");
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        NBTTagList t = new NBTTagList();
        for (Map.Entry<Long, TunnelRec> e : tunnels.entrySet()) {
            NBTTagCompound c = new NBTTagCompound();
            c.setLong("p", e.getKey());
            c.setInteger("s", e.getValue().stateId);
            c.setUniqueId("o", e.getValue().owner);
            t.appendTag(c);
        }
        nbt.setTag("tunnels", t);
        int[] rf = new int[refilled.size() * 2];
        int k = 0;
        for (long r : refilled) {
            rf[k++] = (int) (r >> 32);
            rf[k++] = (int) r;
        }
        nbt.setIntArray("refilled", rf);
        NBTTagList sg = new NBTTagList();
        for (SignRec r : signs) sg.appendTag(r.save());
        nbt.setTag("signs", sg);
        NBTTagList l = new NBTTagList();
        for (TorchRec r : torches) {
            NBTTagCompound c = new NBTTagCompound();
            c.setInteger("d", r.dim);
            c.setLong("p", r.pos);
            c.setLong("t", r.placedAt);
            l.appendTag(c);
        }
        nbt.setTag("torches", l);
        nbt.setBoolean("entitySpawned", entitySpawned);
        if (entityId != null) {
            nbt.setUniqueId("entityId", entityId);
        }
        nbt.setBoolean("nightActive", nightActive);
        nbt.setBoolean("nightDone", nightDone);
        nbt.setLong("nightTime", nightTime);
        nbt.setBoolean("mazeBuilt", mazeBuilt);
        nbt.setBoolean("hallwayBuilt", hallwayBuilt);
        nbt.setBoolean("leverPulled", leverPulled);
        nbt.setInteger("nextCage", nextCage);
        nbt.setIntArray("closedEdges", toArray(closedEdges));
        nbt.setIntArray("lostRooms", toArray(lostRooms));
        nbt.setInteger("afterMax", afterMax);
        nbt.setBoolean("treesGone", treesGone);
        nbt.setBoolean("monumentPlaced", monumentPlaced);
        nbt.setBoolean("monumentBuilt", monumentBuilt);
        nbt.setInteger("monumentX", monumentX);
        nbt.setInteger("monumentY", monumentY);
        nbt.setInteger("monumentZ", monumentZ);
        nbt.setInteger("monumentProgress", monumentProgress);
        return nbt;
    }

    private static int[] toArray(Set<Integer> set) {
        int[] a = new int[set.size()];
        int k = 0;
        for (int v : set) a[k++] = v;
        return a;
    }

    public static int day(World overworld) {
        return (int) (overworld.getWorldTime() / 24000L) + 1;
    }
}
