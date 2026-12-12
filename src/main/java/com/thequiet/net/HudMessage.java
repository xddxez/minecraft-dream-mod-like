package com.thequiet.net;

import com.thequiet.client.ClientHud;
import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/** Server to client: the maze timer (seconds, -1 for none) and the lever-finder word (-1 for none). */
public class HudMessage implements IMessage {
    public int seconds;
    public int word;

    public HudMessage() {}

    public HudMessage(int seconds, int word) {
        this.seconds = seconds;
        this.word = word;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        seconds = buf.readShort();
        word = buf.readByte();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeShort(seconds);
        buf.writeByte(word);
    }

    public static class Handler implements IMessageHandler<HudMessage, IMessage> {
        @Override
        public IMessage onMessage(HudMessage message, MessageContext ctx) {
            // Only ever registered for the client side; ClientHud is not loaded on a server.
            ClientHud.receive(message.seconds, message.word);
            return null;
        }
    }
}
