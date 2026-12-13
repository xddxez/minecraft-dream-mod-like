package com.thequiet.net;

import com.thequiet.client.ClientHud;
import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/**
 * Server to client, twice a second while you are in the planks.
 * mode: -1 nothing, 0 the 5:00 maze timer, 1 the 30-second escape timer, 2 the "*" tracker,
 * 3 the hide and seek minute (shown in the overworld too).
 * value: seconds left (modes 0 and 1) or blocks away (mode 2).
 * word: the lever-finder-5000 word (-1 for none). outline: draw the exit through the walls.
 */
public class HudMessage implements IMessage {
    public static final int NONE = -1, MAZE_TIMER = 0, ESCAPE_TIMER = 1, TRACKER = 2, GAME_TIMER = 3;

    public int mode;
    public int value;
    public int word;
    public boolean outline;

    public HudMessage() {}

    public HudMessage(int mode, int value, int word, boolean outline) {
        this.mode = mode;
        this.value = value;
        this.word = word;
        this.outline = outline;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        mode = buf.readByte();
        value = buf.readShort();
        word = buf.readByte();
        outline = buf.readBoolean();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeByte(mode);
        buf.writeShort(value);
        buf.writeByte(word);
        buf.writeBoolean(outline);
    }

    public static class Handler implements IMessageHandler<HudMessage, IMessage> {
        @Override
        public IMessage onMessage(HudMessage message, MessageContext ctx) {
            // Only ever registered for the client side; ClientHud is not loaded on a server.
            ClientHud.receive(message.mode, message.value, message.word, message.outline);
            return null;
        }
    }
}
