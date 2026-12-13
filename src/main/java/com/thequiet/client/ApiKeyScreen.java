package com.thequiet.client;

import com.thequiet.QuietConfig;
import com.thequiet.TheQuiet;
import com.thequiet.ai.ApiKeys;
import com.thequiet.net.ApiKeyMessage;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.ChatAllowedCharacters;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import org.lwjgl.input.Keyboard;

/**
 * The API screen: paste or type the DeepSeek key. It shows as stars (only the last 4 characters show, to check
 * the paste). From the main menu it is saved for this game's single-player worlds; from the pause menu on a
 * server it is sent to that server, which takes it only from an operator.
 */
public class ApiKeyScreen extends GuiScreen {
    private final GuiScreen parent;
    private final StringBuilder key = new StringBuilder();
    private boolean remote;
    private String status = "";
    private int statusColor = 0xA0A0A0;

    public ApiKeyScreen(GuiScreen parent) {
        this.parent = parent;
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        remote = mc.world != null && !mc.isIntegratedServerRunning();
        buttonList.clear();
        int y = height / 2 + 34;
        buttonList.add(new GuiButton(0, width / 2 - 154, y, 100, 20, "Save"));
        buttonList.add(new GuiButton(1, width / 2 - 50, y, 100, 20, "Remove key"));
        buttonList.add(new GuiButton(2, width / 2 + 54, y, 100, 20, "Cancel"));
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        key.setLength(0);
    }

    @Override
    protected void keyTyped(char c, int code) {
        if (code == Keyboard.KEY_ESCAPE) {
            mc.displayGuiScreen(parent);
        } else if (GuiScreen.isKeyComboCtrlV(code)) {
            String clip = GuiScreen.getClipboardString();
            if (clip != null) {
                for (char ch : clip.trim().toCharArray()) {
                    if (key.length() < ApiKeys.MAX_LENGTH && ChatAllowedCharacters.isAllowedCharacter(ch)) key.append(ch);
                }
            }
        } else if (code == Keyboard.KEY_BACK) {
            if (key.length() > 0) key.setLength(key.length() - 1);
        } else if (code == Keyboard.KEY_RETURN || code == Keyboard.KEY_NUMPADENTER) {
            save(key.toString());
        } else if (ChatAllowedCharacters.isAllowedCharacter(c) && key.length() < ApiKeys.MAX_LENGTH) {
            key.append(c);
        }
    }

    @Override
    protected void actionPerformed(GuiButton b) {
        if (b.id == 0) save(key.toString());
        else if (b.id == 1) apply("");
        else if (b.id == 2) mc.displayGuiScreen(parent);
    }

    private void save(String typed) {
        String k = ApiKeys.clean(typed);
        if (k == null) {
            status = "That key has spaces or unusual characters in it.";
            statusColor = 0xFF5555;
            return;
        }
        if (k.isEmpty()) {
            status = "Type or paste a key first.";
            statusColor = 0xFF5555;
            return;
        }
        apply(k);
    }

    private void apply(String k) {
        if (remote) {
            TheQuiet.NET.sendToServer(new ApiKeyMessage(k));
            mc.displayGuiScreen(null);
            if (mc.player != null) {
                TextComponentString note = new TextComponentString("Sent to the server. It answers in chat.");
                note.getStyle().setColor(TextFormatting.GRAY);
                mc.player.sendMessage(note);
            }
            return;
        }
        ApiKeys.save(k);
        key.setLength(0);
        status = k.isEmpty() ? "Key removed. Your worlds play without the AI."
                : "Saved. It works right away; type !api in a world to test it.";
        statusColor = k.isEmpty() ? 0xA0A0A0 : 0x55FF55;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        int cx = width / 2, top = height / 2 - 70;
        drawCenteredString(fontRenderer, "DeepSeek API key", cx, top, 0xFFFFFF);
        String where = remote ? "This sends the key to the server you're on. Only an operator can set it."
                : "This key is used by the worlds you play on this computer.";
        drawCenteredString(fontRenderer, where, cx, top + 16, 0xA0A0A0);
        if (!remote) {
            String cur = QuietConfig.deepseekApiKey == null ? "" : QuietConfig.deepseekApiKey.trim();
            drawCenteredString(fontRenderer, cur.isEmpty() ? "No key is set." : "A key is set, ending in "
                    + cur.substring(Math.max(0, cur.length() - 4)) + ".", cx, top + 28, 0xA0A0A0);
        }
        drawCenteredString(fontRenderer, "Paste it with Ctrl+V (Cmd+V on Mac), then press Save.", cx, top + 46, 0xFFFFFF);

        int bx = cx - 150, by = top + 62;
        drawRect(bx - 1, by - 1, bx + 301, by + 21, 0xFFA0A0A0);
        drawRect(bx, by, bx + 300, by + 20, 0xFF000000);
        StringBuilder shown = new StringBuilder();
        int n = key.length();
        for (int i = 0; i < Math.min(n, 30); i++) shown.append('*');
        if (n > 4) shown.append(" ").append(key.substring(n - 4));
        if ((System.currentTimeMillis() / 500) % 2 == 0) shown.append('_');
        drawString(fontRenderer, shown.toString(), bx + 5, by + 6, 0xE0E0E0);
        if (n > 0) drawString(fontRenderer, n + " characters", bx + 300 - fontRenderer.getStringWidth(n + " characters") - 5, by + 6, 0x707070);

        if (!status.isEmpty()) drawCenteredString(fontRenderer, status, cx, by + 26, statusColor);
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return true;
    }
}
