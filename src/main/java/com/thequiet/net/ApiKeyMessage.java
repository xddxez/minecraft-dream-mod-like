package com.thequiet.net;

import com.thequiet.ai.ApiKeys;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/** Client to server: an operator typed a DeepSeek key into the API screen (empty removes it). */
public class ApiKeyMessage implements IMessage {
    public String key = "";

    public ApiKeyMessage() {}

    public ApiKeyMessage(String key) {
        this.key = key;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        key = ByteBufUtils.readUTF8String(buf);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        ByteBufUtils.writeUTF8String(buf, key.length() > 400 ? key.substring(0, 400) : key);
    }

    public static class Handler implements IMessageHandler<ApiKeyMessage, IMessage> {
        @Override
        public IMessage onMessage(ApiKeyMessage m, MessageContext ctx) {
            EntityPlayerMP p = ctx.getServerHandler().player;
            p.getServerWorld().addScheduledTask(() -> ApiKeys.fromPlayer(p, m.key));
            return null;
        }
    }
}
