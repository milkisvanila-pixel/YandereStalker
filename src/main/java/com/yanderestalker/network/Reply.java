package com.yanderestalker.network;

import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.network.RegistryFriendlyByteBuf;

public record Reply(int action, String text) implements CustomPacketPayload {
    public Reply { if(text.length()>4000) text=text.substring(text.length()-4000); }
    public static final Type<Reply> TYPE = new Type<>(Identifier.fromNamespaceAndPath("yandere_stalker","phone_reply"));
    public static final StreamCodec<RegistryFriendlyByteBuf,Reply> CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT,Reply::action,ByteBufCodecs.stringUtf8(4096),Reply::text,Reply::new);
    @Override public Type<Reply> type() { return TYPE; }
}
