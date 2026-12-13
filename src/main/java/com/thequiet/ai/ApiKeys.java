package com.thequiet.ai;

import com.thequiet.QuietConfig;
import com.thequiet.TheQuiet;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.common.config.Config;
import net.minecraftforge.common.config.ConfigManager;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Setting the DeepSeek key from the in-game API screen. The key is never written to the log. */
public final class ApiKeys {
    public static final int MAX_LENGTH = 200;
    private static final Map<UUID, Long> LAST = new HashMap<>();

    private ApiKeys() {}

    /** Keeps only plain printable characters; returns null if the key has anything else in it. */
    public static String clean(String key) {
        if (key == null) return "";
        String k = key.trim();
        if (k.length() > MAX_LENGTH) return null;
        for (int i = 0; i < k.length(); i++) {
            char c = k.charAt(i);
            if (c < 33 || c > 126) return null;
        }
        return k;
    }

    /** Puts the key in the config file and uses it right away (empty removes it). */
    public static void save(String key) {
        QuietConfig.deepseekApiKey = key;
        ConfigManager.sync(TheQuiet.MODID, Config.Type.INSTANCE);
    }

    /** A player on a server sent a key from the API screen. */
    public static void fromPlayer(EntityPlayerMP p, String key) {
        if (!AiDirector.allowed(p)) {
            say(p, "Only an operator can set this server's DeepSeek key.", TextFormatting.RED);
            return;
        }
        long now = System.currentTimeMillis();
        Long last = LAST.get(p.getUniqueID());
        if (last != null && now - last < 5000) return;
        LAST.put(p.getUniqueID(), now);
        String k = clean(key);
        if (k == null) {
            say(p, "That key has spaces or unusual characters in it, so it wasn't saved.", TextFormatting.RED);
            return;
        }
        boolean wasOn = DeepSeek.hasKey();
        save(k);
        AiActions.LOG.info("{} {} the DeepSeek key from the API screen", p.getName(), k.isEmpty() ? "removed" : "set");
        if (k.isEmpty()) {
            say(p, "DeepSeek key removed from the server. The game plays without the AI.", TextFormatting.GRAY);
            return;
        }
        say(p, "DeepSeek key saved on the server. Type !api to test it.", TextFormatting.GREEN);
        if (!wasOn) {
            // everyone already online gets the same note new players get
            for (EntityPlayerMP o : p.getServer().getPlayerList().getPlayers()) AiDirector.onLogin(o);
        }
    }

    private static void say(EntityPlayerMP p, String text, TextFormatting color) {
        TextComponentString msg = new TextComponentString(text);
        msg.getStyle().setColor(color);
        p.sendMessage(msg);
    }
}
