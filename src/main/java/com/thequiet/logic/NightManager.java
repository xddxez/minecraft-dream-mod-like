package com.thequiet.logic;

import com.thequiet.QuietConfig;
import com.thequiet.world.QuietData;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;

/** Feature 3: from day 4, going underground locks the world at midnight until the entity kills someone. */
public final class NightManager {
    private NightManager() {}

    public static void tick(WorldServer ow, QuietData data, int day) {
        if (data.nightActive) {
            if (ow.getGameRules().getBoolean("doDaylightCycle")) {
                ow.getGameRules().setOrCreateGameRule("doDaylightCycle", "false");
            }
            if (ow.getWorldTime() != data.nightTime) {
                ow.setWorldTime(data.nightTime);
            }
            return;
        }
        if (data.nightDone || day < 4) return;
        for (EntityPlayer p : ow.playerEntities) {
            if (p.isSpectator() || Afterlife.isIn(p)) continue;
            BlockPos head = new BlockPos(p).up();
            if (p.posY < QuietConfig.caveLevel && !ow.canSeeSky(head)) {
                data.nightActive = true;
                data.nightTime = (long) (day - 1) * 24000L + 18000L;
                ow.setWorldTime(data.nightTime);
                ow.getGameRules().setOrCreateGameRule("doDaylightCycle", "false");
                data.markDirty();
                return;
            }
        }
    }

    /** The entity killed someone: the sun comes back. */
    public static void end(WorldServer ow, QuietData data) {
        if (!data.nightActive) return;
        data.nightActive = false;
        data.nightDone = true;
        ow.getGameRules().setOrCreateGameRule("doDaylightCycle", "true");
        ow.setWorldTime((ow.getWorldTime() / 24000L + 1L) * 24000L + 1000L);
        data.markDirty();
    }
}
