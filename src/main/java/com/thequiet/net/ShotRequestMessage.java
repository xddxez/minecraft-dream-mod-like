package com.thequiet.net;

import com.thequiet.client.ScreenGrab;
import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/** Server to client: please send one small picture of your screen for the AI (request number attached). */
public class ShotRequestMessage implements IMessage {
    public int request;

    public ShotRequestMessage() {}

    public ShotRequestMessage(int request) {
        this.request = request;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        request = buf.readInt();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(request);
    }

    public static class Handler implements IMessageHandler<ShotRequestMessage, IMessage> {
        @Override
        public IMessage onMessage(ShotRequestMessage message, MessageContext ctx) {
            // Only registered for the client side.
            ScreenGrab.request(message.request);
            return null;
        }
    }
}
