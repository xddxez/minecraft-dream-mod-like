package com.thequiet.net;

import com.thequiet.client.AfterlifeClient;
import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/**
 * Server to client, once a second in the overworld: how far past the plank rooms you are.
 * 0 or 1 nothing yet, 2 the black moon, 3 the black moon and the glitched textures.
 */
public class StageMessage implements IMessage {
    public int stage;

    public StageMessage() {}

    public StageMessage(int stage) {
        this.stage = stage;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        stage = buf.readByte();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeByte(stage);
    }

    public static class Handler implements IMessageHandler<StageMessage, IMessage> {
        @Override
        public IMessage onMessage(StageMessage message, MessageContext ctx) {
            // Only registered for the client side.
            AfterlifeClient.receive(message.stage);
            return null;
        }
    }
}
