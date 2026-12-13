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
 * "!talk message" (operators only, for testing): the message goes to DeepSeek and its answer is shown only to
 * the player who typed it. Nobody else sees either line. Ordinary chat is still never answered.
 */
public final class AiTalk {
    private static final int MAX_IN = 200, MAX_OUT = 250;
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
        String user = "TALK TEST. The server owner is speaking to you directly, to test you. Only they will see your answer.\n"
                + "Stay fully in character as the being described above. Never say you are an AI.\n"
                + "Their message: \"" + msg.replace("\"", "'") + "\"\n"
                + "Answer in one or two short, eerie sentences. Answer with JSON: {\"say\":\"...\"}";
        String name = p.getName();
        MinecraftServer server = p.getServer();
        DeepSeek.ask(AiInstructions.load(), user, r -> {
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
            say(pl, "[???] " + said, TextFormatting.DARK_RED);
        });
    }

    private static void say(EntityPlayerMP p, String text, TextFormatting color) {
        TextComponentString msg = new TextComponentString(text);
        msg.getStyle().setColor(color);
        p.sendMessage(msg);
    }
}
