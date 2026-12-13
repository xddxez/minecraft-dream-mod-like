package com.thequiet.ai;

import com.google.gson.JsonObject;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * "!talk message" (operators only, for testing): the message goes to DeepSeek as a normal assistant (not the
 * haunting instructions) and its answer is shown only to the player who typed it. Nobody else sees either line.
 * Ordinary chat is still never answered.
 */
public final class AiTalk {
    private static final int MAX_IN = 200, MAX_OUT = 600;
    private static final Map<UUID, Long> LAST = new HashMap<>();
    private static final Set<UUID> WAITING = new HashSet<>();

    private AiTalk() {}

    public static void reset() {
        LAST.clear();
        WAITING.clear();
    }

    public static void run(EntityPlayerMP p, String text) {
        if (!AiDirector.allowed(p)) {
            say(p, "Only the server owner or an operator can use !talk.", TextFormatting.GRAY);
            return;
        }
        if (!DeepSeek.hasKey()) {
            say(p, AiError.text(AiError.NO_KEY) + ". Add it with the API button in the pause menu.", TextFormatting.RED);
            return;
        }
        String msg = text == null ? "" : text.trim();
        if (msg.isEmpty()) {
            say(p, "Type !talk and then your message, for example: !talk who are you", TextFormatting.GRAY);
            return;
        }
        if (msg.length() > MAX_IN) msg = msg.substring(0, MAX_IN);
        UUID id = p.getUniqueID();
        long now = System.currentTimeMillis();
        Long last = LAST.get(id);
        if (WAITING.contains(id) || (last != null && now - last < 3000)) {
            say(p, "Still waiting for the last answer.", TextFormatting.GRAY);
            return;
        }
        LAST.put(id, now);
        WAITING.add(id);
        say(p, "> " + msg, TextFormatting.DARK_GRAY);
        String system = "You are a helpful assistant. The owner of a Minecraft server is talking to you through the !talk "
                + "test command of their mod, The Quiet, to check that you work. Answer normally and helpfully, as yourself, "
                + "not in any character. Keep it short, because your answer shows in Minecraft chat (a few sentences at most, "
                + "plain text, no markdown). Answer with JSON: {\"say\":\"your answer\"}";
        String name = p.getName();
        MinecraftServer server = p.getServer();
        DeepSeek.ask(system, msg, r -> {
            WAITING.remove(id);
            EntityPlayerMP pl = server == null ? null : server.getPlayerList().getPlayerByUsername(name);
            if (pl == null) return;
            if (!r.ok) {
                say(pl, "!talk failed: " + r.error + ".", TextFormatting.RED);
                return;
            }
            JsonObject a = DeepSeek.parseObject(r.content);
            if (a == null) {
                say(pl, "!talk failed: " + AiError.text(AiError.NOT_JSON) + ".", TextFormatting.RED);
                return;
            }
            String said = AiActions.str(a, "say");
            if (said == null || said.trim().isEmpty()) {
                say(pl, "!talk failed: " + AiError.text(AiError.NO_TALK) + ".", TextFormatting.RED);
                return;
            }
            said = said.replace('\n', ' ').replace('\r', ' ').trim();
            if (said.length() > MAX_OUT) said = said.substring(0, MAX_OUT);
            say(pl, "[DeepSeek] " + said, TextFormatting.AQUA);
        });
    }

    private static void say(EntityPlayerMP p, String text, TextFormatting color) {
        TextComponentString msg = new TextComponentString(text);
        msg.getStyle().setColor(color);
        p.sendMessage(msg);
    }
}
