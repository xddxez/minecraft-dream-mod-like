package com.thequiet.logic;

import com.thequiet.entity.EntityHidden;
import com.thequiet.world.QuietData;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.WorldServer;

import javax.annotation.Nullable;

/** Feature 7: one entity for the whole world, appearing at noon on day 3. */
public final class EntityManager {
    private EntityManager() {}

    @Nullable
    private static EntityPlayer anyPlayer(WorldServer ow) {
        for (EntityPlayer p : ow.playerEntities) {
            if (!p.isSpectator() && !p.isDead && !Afterlife.isIn(p)) return p;
        }
        return null;
    }

    private static void spawn(WorldServer ow, QuietData data, EntityPlayer near) {
        EntityHidden e = new EntityHidden(ow);
        e.relocateNear(near);
        data.entityId = e.getUniqueID();
        data.entitySpawned = true;
        data.markDirty();
        ow.spawnEntity(e);
    }

    public static void tick(WorldServer ow, QuietData data, int day) {
        if (!data.entitySpawned) {
            boolean time = day > 3 || (day == 3 && ow.getWorldTime() % 24000L >= 6000L);
            if (time) {
                EntityPlayer p = anyPlayer(ow);
                if (p != null) spawn(ow, data, p);
            }
            return;
        }
        if (ow.getTotalWorldTime() % 100 != 0) return;
        Entity e = data.entityId == null ? null : ow.getEntityFromUuid(data.entityId);
        if (e == null || e.isDead) {
            // Its chunk unloaded or it got lost: it finds you again.
            EntityPlayer p = anyPlayer(ow);
            if (p != null) spawn(ow, data, p);
        }
    }

    /** Only the current entity may exist; stale copies loading back in are dropped. */
    public static boolean isCurrent(WorldServer ow, Entity e) {
        QuietData data = QuietData.get(ow);
        return data.entityId != null && data.entityId.equals(e.getUniqueID());
    }
}
