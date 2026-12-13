package com.thequiet.net;

import com.thequiet.logic.HallwayEscape;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/** Client to server: the player switched to second or third person inside the cobblestone hallway. */
public class PerspectiveMessage implements IMessage {
    public PerspectiveMessage() {}

    @Override
    public void fromBytes(ByteBuf buf) {}

    @Override
    public void toBytes(ByteBuf buf) {}

    public static class Handler implements IMessageHandler<PerspectiveMessage, IMessage> {
        @Override
        public IMessage onMessage(PerspectiveMessage message, MessageContext ctx) {
            EntityPlayerMP p = ctx.getServerHandler().player;
            p.getServerWorld().addScheduledTask(() -> HallwayEscape.onThirdPerson(p));
            return null;
        }
    }
}
