package com.thequiet.net;

import com.thequiet.ai.Screens;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/**
 * Client to server: one piece of a JPEG screen picture (pieces stay under the 32 KB packet limit).
 * total 0 means the player's game said no (they turned screen pictures off).
 */
public class ShotPartMessage implements IMessage {
    public static final int MAX_PART = 30000;

    public int request;
    public int index;
    public int total;
    public byte[] data = new byte[0];

    public ShotPartMessage() {}

    public ShotPartMessage(int request, int index, int total, byte[] data) {
        this.request = request;
        this.index = index;
        this.total = total;
        this.data = data;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        request = buf.readInt();
        index = buf.readUnsignedByte();
        total = buf.readUnsignedByte();
        int len = buf.readUnsignedShort();
        if (len > MAX_PART || len > buf.readableBytes()) {
            data = new byte[0];
            total = -1; // broken: ignored
            return;
        }
        data = new byte[len];
        buf.readBytes(data);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(request);
        buf.writeByte(index);
        buf.writeByte(total);
        buf.writeShort(data.length);
        buf.writeBytes(data);
    }

    public static class Handler implements IMessageHandler<ShotPartMessage, IMessage> {
        @Override
        public IMessage onMessage(ShotPartMessage m, MessageContext ctx) {
            EntityPlayerMP p = ctx.getServerHandler().player;
            p.getServerWorld().addScheduledTask(() -> Screens.receive(p, m.request, m.index, m.total, m.data));
            return null;
        }
    }
}
